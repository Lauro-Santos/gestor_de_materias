package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos.Importacao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.documentos.DocumentoDuplicado;
import gestormaterias.dominio.documentos.PdfInvalido;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.rascunhos.EstadoRascunho;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Importação de PDF, rascunhos, duplicidade e correção do PDF original (§2, §5, §6 e §8). */
class RascunhosSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:00:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    ServicoDeRascunhos rascunhos;
    String pl;
    String ana;
    String bruno;
    Path pdfA;
    Path pdfB;

    @BeforeEach
    void preparar() {
        abrir();
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        bruno = amb.s.autores().cadastrar(adm, 2026, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        pdfA = Pdfs.criar(pasta.resolve("Projeto A.pdf"), 2, "Projeto ficticio A");
        pdfB = Pdfs.criar(pasta.resolve("Projeto B.pdf"), 1, "Projeto ficticio B");
    }

    void abrir() {
        amb = Ambiente.abrir(pasta.resolve("dados").resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        rascunhos = amb.s.rascunhos();
    }

    /**
     * Importa, preenche e protocola. As ementas daqui ("Dispõe sobre Projeto A.pdf") são parecidas
     * de propósito: quem protocola confere o alerta de semelhança e segue (§8).
     */
    Materia protocolar(Path pdf) {
        Rascunho r = rascunhos.importar(adm, pdf).rascunho();
        rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre " + pdf.getFileName(), List.of(ana));
        try {
            return amb.s.materias().protocolar(adm, r.id());
        } catch (gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar e) {
            return amb.s.materias().protocolar(adm, r.id(), e.semelhancas().stream()
                    .map(gestormaterias.dominio.semelhanca.Semelhanca::materiaId).collect(java.util.stream.Collectors.toSet()));
        }
    }

    int maiorNumeroGeral() {
        return amb.s.numeracao().consultar(adm, Escopo.geral(2026)).maiorAtribuido();
    }

    List<EventoDeAuditoria> auditoria(ObjetoAuditado objeto, String id) {
        return amb.s.auditoria().listar(adm, FiltroDeAuditoria.doRegistro(objeto, id));
    }

    @Nested
    @DisplayName("importação e rascunho")
    class Importacao_ {
        @Test
        void importarCriaRascunhoSemConsumirNumero() throws Exception {
            Importacao i = rascunhos.importar(adm, pdfA);
            assertFalse(i.retomado());
            Rascunho r = i.rascunho();
            assertEquals(EstadoRascunho.ABERTO, r.estado());
            assertEquals("Projeto A.pdf", r.nomeArquivo());
            assertEquals(2, i.documento().paginas());
            assertEquals(0, i.documento().assinaturas());
            assertEquals(0, maiorNumeroGeral());
            assertArrayEquals(Files.readAllBytes(pdfA),
                    Files.readAllBytes(rascunhos.caminhoDoPdf(adm, r.documentoHash())));

            List<EventoDeAuditoria> ev = auditoria(ObjetoAuditado.RASCUNHO, r.id());
            assertEquals(1, ev.size());
            assertEquals(AcaoAuditada.RASCUNHO_CRIADO, ev.getFirst().acao());
            assertEquals(r.documentoHash(), ev.getFirst().depois().get("SHA-256"));
        }

        @Test
        @DisplayName("importar o mesmo PDF de novo retoma o rascunho aberto (§8)")
        void mesmoPdfRetomaRascunho() {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            Path copia = Pdfs.escrever(pasta.resolve("outro nome.pdf"), lerBytes(pdfA));
            Importacao i = rascunhos.importar(adm, copia);
            assertTrue(i.retomado());
            assertEquals(r.id(), i.rascunho().id());
            assertEquals(1, rascunhos.abertos(adm).size());
        }

        @Test
        @DisplayName("rascunho incompleto sobrevive ao fechamento do aplicativo (AC08)")
        void rascunhoPersisteAposReabrir() {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            rascunhos.salvar(adm, r.id(), pl, null, List.of(bruno, ana));
            abrir();
            Rascunho lido = rascunhos.buscar(adm, r.id()).orElseThrow();
            assertEquals(pl, lido.tipoId().orElseThrow());
            assertTrue(lido.ementa().isEmpty());
            assertEquals(List.of(bruno, ana), lido.autorIds());
            assertEquals(0, maiorNumeroGeral());
        }

        @Test
        void protocolarRascunhoIncompletoNaoConsomeNumero() {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            rascunhos.salvar(adm, r.id(), pl, null, List.of(ana));
            ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id()));
            assertEquals("ementa é obrigatório", e.getMessage());
            rascunhos.salvar(adm, r.id(), null, "Dispõe sobre algo", List.of(ana));
            assertEquals("informe o tipo da matéria",
                    assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id())).getMessage());
            rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre algo", List.of());
            assertEquals("informe ao menos um autor",
                    assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id())).getMessage());
            assertEquals(0, maiorNumeroGeral());
            assertEquals(EstadoRascunho.ABERTO, rascunhos.buscar(adm, r.id()).orElseThrow().estado());
        }

        @Test
        void protocolarGuardaOPdfOriginalEEncerraORascunho() {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre a praça", List.of(ana, bruno));
            Materia m = amb.s.materias().protocolar(adm, r.id());

            VersaoDaMateria v = m.vigente();
            assertEquals("PL 001/2026", v.identificacao());
            assertEquals(r.documentoHash(), v.pdfOriginal().orElseThrow());
            assertEquals("Projeto A.pdf", v.nomeArquivoOriginal());
            Rascunho encerrado = rascunhos.buscar(adm, r.id()).orElseThrow();
            assertEquals(EstadoRascunho.PROTOCOLADO, encerrado.estado());
            assertEquals(m.id(), encerrado.materiaId().orElseThrow());
            assertTrue(rascunhos.abertos(adm).isEmpty());
            assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id()));
            assertThrows(ErroDeDominio.class, () -> rascunhos.salvar(adm, r.id(), pl, "outra", List.of(ana)));

            EventoDeAuditoria ev = auditoria(ObjetoAuditado.MATERIA, m.id()).getFirst();
            assertEquals("Projeto A.pdf (SHA-256 " + r.documentoHash() + ")", ev.depois().get("PDF original"));
            assertEquals(r.id(), ev.depois().get("rascunho"));
        }

        @Test
        void descartarRascunho() {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            rascunhos.descartar(adm, r.id());
            assertTrue(rascunhos.abertos(adm).isEmpty());
            assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id()));
            assertEquals(AcaoAuditada.RASCUNHO_DESCARTADO, auditoria(ObjetoAuditado.RASCUNHO, r.id()).getFirst().acao());

            Importacao de_novo = rascunhos.importar(adm, pdfA);
            assertFalse(de_novo.retomado(), "o descartado não é retomado; nasce outro rascunho");
            assertNotEquals(r.id(), de_novo.rascunho().id());
        }

        @Test
        @DisplayName("o arquivo guardado é a cópia feita na importação, mesmo que o original mude depois")
        void copiaInternaIndependeDoArquivoDoUsuario() throws Exception {
            byte[] original = Files.readAllBytes(pdfA);
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            Pdfs.criar(pdfA, 1, "conteudo trocado depois");
            assertArrayEquals(original, Files.readAllBytes(rascunhos.caminhoDoPdf(adm, r.documentoHash())));
            rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre algo", List.of(ana));
            assertEquals(r.documentoHash(),
                    amb.s.materias().protocolar(adm, r.id()).vigente().pdfOriginal().orElseThrow());
        }

        @Test
        void pdfInvalidoNaoCriaRascunhoNemDeixaArquivo() throws Exception {
            Path ruim = Pdfs.escrever(pasta.resolve("planilha.pdf"), "a;b;c".getBytes(StandardCharsets.UTF_8));
            assertThrows(PdfInvalido.class, () -> rascunhos.importar(adm, ruim));
            Path senha = Pdfs.protegido(pasta.resolve("senha.pdf"), "x", "abrir");
            assertThrows(PdfInvalido.class, () -> rascunhos.importar(adm, senha));
            assertTrue(rascunhos.abertos(adm).isEmpty());
            try (Stream<Path> s = Files.walk(pasta.resolve("dados").resolve("documentos"))) {
                assertEquals(0, s.filter(Files::isRegularFile).count());
            }
        }

        @Test
        void pdfGuardadoAlteradoForaDoSistemaImpedeOProtocolo() throws Exception {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre algo", List.of(ana));
            Path guardado = rascunhos.caminhoDoPdf(adm, r.documentoHash());
            guardado.toFile().setWritable(true);
            Files.write(guardado, lerBytes(pdfB));
            assertThrows(IllegalStateException.class, () -> amb.s.materias().protocolar(adm, r.id()));
            assertEquals(0, maiorNumeroGeral(), "a reserva foi descartada");
            assertEquals(EstadoRascunho.ABERTO, rascunhos.buscar(adm, r.id()).orElseThrow().estado());
        }

        @Test
        void exigePermissaoDeProtocolar() {
            Sessao consulta = amb.operador("consulta", Permissao.CONSULTAR);
            assertThrows(AcessoNegado.class, () -> rascunhos.importar(consulta, pdfA));
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            assertThrows(AcessoNegado.class, () -> rascunhos.abertos(consulta));
            assertThrows(AcessoNegado.class, () -> rascunhos.salvar(consulta, r.id(), pl, "x", List.of()));
            assertThrows(AcessoNegado.class, () -> rascunhos.descartar(consulta, r.id()));
            assertThrows(AcessoNegado.class, () -> amb.s.materias().protocolar(consulta, r.id()));

            Sessao protocolista = amb.operador("protocolista", Permissao.PROTOCOLAR);
            Rascunho proprio = rascunhos.importar(protocolista, pdfB).rascunho();
            rascunhos.salvar(protocolista, proprio.id(), pl, "Dispõe sobre algo", List.of(ana));
            assertEquals("PL 001/2026", amb.s.materias().protocolar(protocolista, proprio.id()).vigente().identificacao());
        }
    }

    @Nested
    @DisplayName("rascunho é privado de quem o criou")
    class Privacidade {
        @Test
        @DisplayName("nenhum outro usuário vê, altera, descarta ou protocola o rascunho, nem o suporte")
        void outrosNaoEnxergam() {
            Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
            Sessao colega = amb.operador("colega", Permissao.PROTOCOLAR);
            for (Sessao outro : List.of(colega, amb.suporte)) {
                assertTrue(rascunhos.abertos(outro).isEmpty());
                assertTrue(rascunhos.buscar(outro, r.id()).isEmpty());
                assertEquals("rascunho não encontrado", assertThrows(ErroDeDominio.class,
                        () -> rascunhos.salvar(outro, r.id(), pl, "x", List.of(ana))).getMessage());
                assertThrows(ErroDeDominio.class, () -> rascunhos.descartar(outro, r.id()));
                assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(outro, r.id()));
            }
            assertEquals(1, rascunhos.abertos(adm).size());
            assertEquals(EstadoRascunho.ABERTO, rascunhos.buscar(adm, r.id()).orElseThrow().estado());
        }

        @Test
        @DisplayName("o mesmo PDF em rascunhos de dois usuários: o segundo a protocolar recebe a duplicidade")
        void mesmoPdfEmDoisUsuarios() {
            Sessao colega = amb.operador("colega", Permissao.PROTOCOLAR);
            Rascunho meu = rascunhos.importar(adm, pdfA).rascunho();
            Importacao dele = rascunhos.importar(colega, pdfA);
            assertFalse(dele.retomado(), "o rascunho de outro usuário não é retomado nem revelado");
            assertNotEquals(meu.id(), dele.rascunho().id());

            rascunhos.salvar(adm, meu.id(), pl, "Dispõe sobre a praça", List.of(ana));
            rascunhos.salvar(colega, dele.rascunho().id(), pl, "Dispõe sobre a praça", List.of(ana));
            amb.s.materias().protocolar(adm, meu.id());
            assertThrows(DocumentoDuplicado.class, () -> amb.s.materias().protocolar(colega, dele.rascunho().id()));
            assertEquals(1, maiorNumeroGeral(), "a reserva do segundo foi descartada");
            rascunhos.descartar(colega, dele.rascunho().id());
        }
    }

    @Nested
    @DisplayName("duplicidade (§8)")
    class Duplicidade {
        @Test
        @DisplayName("PDF idêntico ao de matéria vigente é recusado, inclusive para o suporte (AC04)")
        void bloqueiaPdfDeMateriaVigente() {
            Materia m = protocolar(pdfA);
            Path copia = Pdfs.escrever(pasta.resolve("copia renomeada.pdf"), lerBytes(pdfA));
            DocumentoDuplicado e = assertThrows(DocumentoDuplicado.class, () -> rascunhos.importar(amb.suporte, copia));
            assertEquals(m.id(), e.materiaId());
            assertEquals("este PDF é idêntico ao da matéria PL 001/2026 (protocolo geral 001/2026), que está vigente",
                    e.getMessage());
            assertTrue(rascunhos.abertos(adm).isEmpty());
        }

        @Test
        @DisplayName("PDF de matéria cancelada pode ser importado de novo, como novo registro (§6)")
        void permitePdfDeMateriaCancelada() {
            Materia m = protocolar(pdfA);
            amb.s.materias().cancelar(adm, Ambiente.SENHA, m.id(), "protocolado por engano");
            Materia nova = protocolar(pdfA);
            assertNotEquals(m.id(), nova.id());
            assertEquals("PL 001/2026", nova.vigente().identificacao(), "reutiliza o número da cancelada");
        }

        @Test
        @DisplayName("o banco também recusa dois vínculos vigentes com o mesmo PDF")
        void bancoRecusaDuplicidade() throws SQLException {
            Materia m = protocolar(pdfA);
            Materia outra = protocolar(pdfB);
            try (Connection c = amb.banco.conectar(); Statement st = c.createStatement()) {
                SQLException e = assertThrows(SQLException.class, () -> st.executeUpdate(
                        "UPDATE documentos_vigentes SET documento = '" + m.vigente().pdfOriginal().orElseThrow()
                                + "' WHERE materia_id = '" + outra.id() + "'"));
                assertTrue(e.getMessage().contains("UNIQUE"), e.getMessage());
            }
        }
    }

    @Nested
    @DisplayName("correção do PDF original (§6)")
    class CorrecaoDoPdf {
        @Test
        void substituiOPdfCriandoNovaVersao() {
            Materia m = protocolar(pdfA);
            String hashA = m.vigente().pdfOriginal().orElseThrow();
            Path novo = Pdfs.criar(pasta.resolve("Projeto A corrigido.pdf"), 3, "Projeto ficticio A corrigido");

            Materia c = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                    Correcao.motivo("arquivo enviado sem o anexo").pdfOriginal(novo).montar());

            VersaoDaMateria v2 = c.vigente();
            assertEquals(2, v2.versao());
            assertEquals(java.util.Set.of(CampoCorrigivel.PDF_ORIGINAL), v2.camposAlterados());
            assertEquals("Projeto A corrigido.pdf", v2.nomeArquivoOriginal());
            assertNotEquals(hashA, v2.pdfOriginal().orElseThrow());
            assertEquals(hashA, c.versoes().getFirst().pdfOriginal().orElseThrow(), "a versão 1 não muda");
            assertEquals(3, rascunhos.documento(adm, v2.documentoOriginal()).orElseThrow().paginas());
            assertTrue(Files.exists(rascunhos.caminhoDoPdf(adm, hashA)), "o PDF anterior continua guardado");

            EventoDeAuditoria ev = auditoria(ObjetoAuditado.MATERIA, m.id()).getFirst();
            assertEquals(AcaoAuditada.MATERIA_CORRIGIDA, ev.acao());
            assertEquals("Projeto A.pdf (SHA-256 " + hashA + ")", ev.antes().get("PDF original"));

            // O PDF substituído deixou de ser vigente: pode ser importado de novo.
            assertFalse(rascunhos.importar(adm, pdfA).retomado());
        }

        @Test
        void recusaPdfDeOutraMateriaVigenteEMesmoPdf() {
            Materia a = protocolar(pdfA);
            protocolar(pdfB);
            assertThrows(DocumentoDuplicado.class, () -> amb.s.materias().corrigir(adm, Ambiente.SENHA, a.id(),
                    Correcao.motivo("troca").pdfOriginal(pdfB).montar()));
            Path mesmo = Pdfs.escrever(pasta.resolve("mesmo.pdf"), lerBytes(pdfA));
            assertEquals("a correção não altera nenhum campo", assertThrows(ErroDeDominio.class,
                    () -> amb.s.materias().corrigir(adm, Ambiente.SENHA, a.id(),
                            Correcao.motivo("troca").pdfOriginal(mesmo).montar())).getMessage());
            assertEquals(1, amb.s.materias().buscar(adm, a.id()).orElseThrow().vigente().versao());
        }

        @Test
        void materiaAntigaSemPdfPodeReceberUm() {
            // Simula um registro legado, sem reabrir um caminho de protocolo sem PDF na aplicação.
            String id = java.util.UUID.randomUUID().toString();
            var reserva = amb.s.numeracao().reservar(id, pl);
            Materia m = amb.uow.executar(repos -> {
                amb.s.numeracao().confirmar(repos, reserva);
                var tipo = repos.tipos().buscar(pl).orElseThrow();
                var autor = repos.autores().buscar(ana).orElseThrow();
                var v = new VersaoDaMateria(1, 2026, pl, tipo.nome(), tipo.sigla().orElse(null),
                        reserva.numeroGeral(), reserva.atribuicaoGeralId(), reserva.numeroMateria(),
                        reserva.atribuicaoMateriaId(), "Matéria anterior ao módulo de PDF",
                        List.of(new gestormaterias.dominio.materias.AutorDaVersao(ana, autor.nome())),
                        agora.get(), null, null, null, null, null, null, java.util.Set.of(), null, agora.get());
                Materia legado = Materia.reconstituir(id, gestormaterias.dominio.materias.EstadoMateria.PROTOCOLADA,
                        List.of(v), agora.get(), null, null);
                repos.materias().salvar(legado);
                return legado;
            });
            assertTrue(m.vigente().pdfOriginal().isEmpty());
            Materia c = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                    Correcao.motivo("digitalização do original").pdfOriginal(pdfA).montar());
            assertEquals("Projeto A.pdf", c.vigente().nomeArquivoOriginal());
            assertThrows(DocumentoDuplicado.class, () -> rascunhos.importar(adm, pdfA));
        }
    }

    @Test
    void naoProtocolaSemRascunhoDePdf() {
        assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, (String) null));
        assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, ""));
        assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, "inexistente"));
        assertEquals(0, maiorNumeroGeral());
        assertTrue(amb.s.materias().listar(adm, 2026).isEmpty());
        assertTrue(amb.uow.<Boolean>ler(r -> r.sequencias().carregar(Escopo.geral(2026)).atribuicoes().isEmpty()));
        Materia m = protocolar(pdfA);
        assertEquals("001/2026", m.vigente().protocoloGeral());
        assertTrue(m.vigente().pdfOriginal().isPresent());
        assertTrue(m.vigente().documentoProtocolado() != null);
    }

    @Test
    void pdfOriginalAusenteNaoConsomeNumeracao() throws Exception {
        Rascunho r = rascunhos.importar(adm, pdfA).rascunho();
        rascunhos.salvar(adm, r.id(), pl, "Projeto de teste", List.of(ana));
        Path guardado = rascunhos.caminhoDoPdf(adm, r.documentoHash());
        guardado.toFile().setWritable(true);
        byte[] bytes = Files.readAllBytes(guardado);
        Files.delete(guardado);

        assertThrows(IllegalStateException.class, () -> amb.s.materias().protocolar(adm, r.id()));
        assertTrue(amb.s.materias().listar(adm, 2026).isEmpty());
        assertEquals(0, maiorNumeroGeral());
        assertEquals(EstadoRascunho.ABERTO, rascunhos.buscar(adm, r.id()).orElseThrow().estado());
        Files.write(guardado, bytes);
        assertEquals("001/2026", amb.s.materias().protocolar(adm, r.id()).vigente().protocoloGeral());
    }

    private static byte[] lerBytes(Path p) {
        try {
            return Files.readAllBytes(p);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
