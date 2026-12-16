package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.externa.ServicoDeCopiaExterna;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.externa.EstadoDaCopia;
import gestormaterias.dominio.externa.SituacaoDaCopia;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Cópia externa na pasta de fácil acesso (§5, §6, AC14), com banco e arquivos reais. */
class CopiaExternaSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    ServicoDeRascunhos rascunhos;
    ServicoDeCopiaExterna copia;
    Path externa;
    String pl;
    String req;
    String ana;

    @BeforeEach
    void preparar() throws Exception {
        amb = Ambiente.abrir(pasta.resolve("dados").resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        rascunhos = amb.s.rascunhos();
        copia = amb.s.copiaExterna();
        externa = Files.createDirectory(pasta.resolve("Protocolos"));
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    Materia protocolar(String nome) {
        return protocolar(Pdfs.criar(pasta.resolve(nome + ".pdf"), 2, nome));
    }

    Materia protocolar(Path pdf) {
        Rascunho r = rascunhos.importar(adm, pdf).rascunho();
        rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre " + pdf.getFileName(), List.of(ana));
        return amb.s.materias().protocolar(adm, r.id());
    }

    byte[] interno(String hash) throws Exception {
        return Files.readAllBytes(rascunhos.caminhoDoPdf(adm, hash));
    }

    SituacaoDaCopia situacao(Materia m) {
        return copia.consultar(adm, m.id()).situacao().orElseThrow();
    }

    List<String> arquivosNaPasta() throws Exception {
        try (Stream<Path> s = Files.walk(externa)) {
            return s.filter(Files::isRegularFile).map(p -> externa.relativize(p).toString().replace('\\', '/'))
                    .sorted().toList();
        }
    }

    @Test
    @DisplayName("sem pasta configurada a cópia fica pendente; ao configurar, todas são gravadas")
    void pendenteAteConfigurar() throws Exception {
        Materia m = protocolar("Praca");
        assertEquals(EstadoDaCopia.PENDENTE, situacao(m).estado());
        assertEquals("pasta externa não configurada", situacao(m).detalhe());

        ServicoDeCopiaExterna.Resumo r = copia.configurarPasta(adm, externa);
        assertEquals(1, r.emDia());
        assertEquals(List.of("2026/Projeto de Lei/PL 001-2026.pdf"), arquivosNaPasta());
        assertArrayEquals(interno(m.vigente().documentoProtocolado()),
                Files.readAllBytes(externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf")));
        assertEquals(EstadoDaCopia.EM_DIA, situacao(m).estado());
        assertEquals(List.of(externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf")),
                copia.consultar(adm, m.id()).arquivos());

        EventoDeAuditoria ev = amb.s.auditoria().listar(adm, FiltroDeAuditoria.doRegistro(ObjetoAuditado.SISTEMA,
                ServicoDeCopiaExterna.CHAVE_PASTA)).getFirst();
        assertEquals(AcaoAuditada.PASTA_EXTERNA_CONFIGURADA, ev.acao());
        assertEquals(externa.toString(), ev.depois().get("pasta externa"));
    }

    @Test
    @DisplayName("PDF assinado: original intacto e comprovante ao lado (§4, APROVADO)")
    void assinadoComComprovante() throws Exception {
        copia.configurarPasta(adm, externa);
        Path pdf = Pdfs.assinado(pasta.resolve("Assinado.pdf"), "Requerimento ficticio", 2);
        Materia m = protocolar(pdf);
        assertEquals(List.of("2026/Projeto de Lei/PL 001-2026 - comprovante.pdf",
                "2026/Projeto de Lei/PL 001-2026.pdf"), arquivosNaPasta());
        assertArrayEquals(Files.readAllBytes(pdf), Files.readAllBytes(externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf")));
        assertArrayEquals(interno(m.vigente().documentoProtocolado()),
                Files.readAllBytes(externa.resolve("2026/Projeto de Lei/PL 001-2026 - comprovante.pdf")));
    }

    @Test
    @DisplayName("correção substitui a cópia; mudança de tipo troca o nome; cancelamento retira (§6)")
    void correcaoECancelamento() throws Exception {
        copia.configurarPasta(adm, externa);
        Materia m = protocolar("Praca");
        Path arquivo = externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf");

        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("selo sobre o texto").selo(m.vigente().selo().comPadrao(PosicaoDoSelo.ler("7")))
                        .montar()).vigente();
        assertArrayEquals(interno(v2.documentoProtocolado()), Files.readAllBytes(arquivo));

        amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("era requerimento").tipo(req).montar());
        assertEquals(List.of("2026/Requerimento/REQ 001-2026.pdf"), arquivosNaPasta());

        Materia c = amb.s.materias().cancelar(adm, Ambiente.SENHA, m.id(), "protocolo em duplicidade");
        assertEquals(List.of(), arquivosNaPasta());
        assertEquals(EstadoDaCopia.EM_DIA, situacao(c).estado());
        assertEquals(List.of(), copia.consultar(adm, m.id()).arquivos());
    }

    @Test
    @DisplayName("AC14: arquivo apagado é regravado na verificação")
    void arquivoApagadoERestaurado() throws Exception {
        copia.configurarPasta(adm, externa);
        protocolar("Praca");
        Files.delete(externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf"));
        ServicoDeCopiaExterna.Resumo r = copia.verificar(adm);
        assertEquals(1, r.emDia());
        assertEquals(List.of("2026/Projeto de Lei/PL 001-2026.pdf"), arquivosNaPasta());
    }

    @Test
    @DisplayName("AC14: arquivo alterado fora do sistema não é sobrescrito; a restauração o renomeia")
    void arquivoAlteradoVaiParaConflito() throws Exception {
        copia.configurarPasta(adm, externa);
        Materia m = protocolar("Praca");
        Path arquivo = externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf");
        Files.writeString(arquivo, "editado por alguém");

        ServicoDeCopiaExterna.Resumo r = copia.verificar(adm);
        assertEquals(1, r.comProblema().size());
        assertEquals(EstadoDaCopia.CONFLITO, situacao(m).estado());
        assertTrue(situacao(m).detalhe().contains("foi alterado fora dele"), situacao(m).detalhe());
        assertEquals("editado por alguém", Files.readString(arquivo), "nada é sobrescrito sem a restauração");
        assertEquals(List.of(situacao(m)), copia.comProblema(adm));

        SituacaoDaCopia s = copia.restaurar(adm, m.id());
        assertEquals(EstadoDaCopia.EM_DIA, s.estado());
        assertArrayEquals(interno(m.vigente().documentoProtocolado()), Files.readAllBytes(arquivo));
        assertEquals("editado por alguém",
                Files.readString(externa.resolve("2026/Projeto de Lei/PL 001-2026 (arquivo anterior).pdf")));
        EventoDeAuditoria ev = amb.s.auditoria().listar(adm, FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA,
                m.id())).stream().filter(e -> e.acao() == AcaoAuditada.COPIA_EXTERNA_RESTAURADA).findFirst().orElseThrow();
        assertEquals("2026/Projeto de Lei/PL 001-2026 (arquivo anterior).pdf", ev.depois().get("arquivos renomeados"));
    }

    @Test
    @DisplayName("arquivo desconhecido já existente no destino não é sobrescrito")
    void arquivoDesconhecidoNoDestino() throws Exception {
        copia.configurarPasta(adm, externa);
        Path arquivo = externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf");
        Files.createDirectories(arquivo.getParent());
        Files.writeString(arquivo, "colocado à mão");
        Materia m = protocolar("Praca");
        assertEquals(EstadoDaCopia.CONFLITO, situacao(m).estado());
        assertEquals("colocado à mão", Files.readString(arquivo));
    }

    @Test
    @DisplayName("arquivo removido do conjunto, mas alterado fora do sistema, não é apagado")
    void naoApagaArquivoAlterado() throws Exception {
        copia.configurarPasta(adm, externa);
        Materia m = protocolar("Praca");
        Path arquivo = externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf");
        Files.writeString(arquivo, "anotado");
        amb.s.materias().cancelar(adm, Ambiente.SENHA, m.id(), "duplicidade");
        assertEquals("anotado", Files.readString(arquivo));
        assertTrue(situacao(m).detalhe().contains("não foi apagado"));
    }

    @Test
    @DisplayName("falha na pasta externa não desfaz o protocolo; a cópia é repetida depois (§5)")
    void falhaNaoDesfazProtocolo() throws Exception {
        copia.configurarPasta(adm, externa);
        Files.delete(externa); // pasta de rede desconectada, por exemplo
        Materia m = protocolar("Praca");
        assertEquals("PL 001/2026", m.vigente().identificacao());
        assertEquals(EstadoDaCopia.PENDENTE, situacao(m).estado());
        assertTrue(situacao(m).detalhe().contains("não foi encontrada"));
        assertFalse(Files.exists(externa), "a pasta não é recriada");

        Files.createDirectory(externa);
        ServicoDeCopiaExterna.Resumo r = copia.sincronizarPendentes(); // como na abertura do aplicativo
        assertEquals(1, r.emDia());
        assertEquals(List.of("2026/Projeto de Lei/PL 001-2026.pdf"), arquivosNaPasta());
    }

    @Test
    @DisplayName("trocar a pasta copia tudo para a nova e deixa a antiga como está")
    void trocaDePasta() throws Exception {
        copia.configurarPasta(adm, externa);
        protocolar("Praca");
        Path nova = Files.createDirectory(pasta.resolve("Nova"));
        assertEquals(1, copia.configurarPasta(adm, nova).emDia());
        assertTrue(Files.exists(nova.resolve("2026/Projeto de Lei/PL 001-2026.pdf")));
        assertTrue(Files.exists(externa.resolve("2026/Projeto de Lei/PL 001-2026.pdf")));
        assertThrows(ErroDeDominio.class, () -> copia.configurarPasta(adm, nova));
    }

    @Test
    void permissoes() {
        Sessao op = amb.operador("leitor", Permissao.CONSULTAR);
        assertThrows(AcessoNegado.class, () -> copia.configurarPasta(op, externa));
        assertThrows(ErroDeDominio.class, () -> copia.verificar(adm), "pasta ainda não configurada");
        copia.configurarPasta(adm, externa);
        assertThrows(AcessoNegado.class, () -> copia.verificar(op));
        Sessao exp = amb.operador("exportador", Permissao.EXPORTAR);
        assertEquals(0, copia.verificar(exp).emDia());
        assertThrows(ErroDeDominio.class, () -> copia.configurarPasta(adm, pasta.resolve("nao-existe")));
    }
}
