package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.documentos.SobreposicaoAConfirmar;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.documentos.DocumentoDuplicado;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.FormaDeEntrega;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Selo, comprovante, prévia e correção do selo, com banco e arquivos reais (§4, §5, §6, §8). */
class SeloSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    ServicoDeRascunhos rascunhos;
    String pl;
    String req;
    String ana;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("dados").resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        rascunhos = amb.s.rascunhos();
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    Rascunho rascunho(Path pdf) {
        Rascunho r = rascunhos.importar(adm, pdf).rascunho();
        return rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre " + pdf.getFileName(), List.of(ana));
    }

    Materia protocolar(Path pdf) {
        return amb.s.materias().protocolar(adm, rascunho(pdf).id());
    }

    Path arquivo(String hash) {
        return rascunhos.caminhoDoPdf(adm, hash);
    }

    static String texto(Path pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            StringBuilder b = new StringBuilder(new PDFTextStripper().getText(doc));
            for (var p : doc.getPages()) {
                for (var a : p.getAnnotations()) {
                    b.append('\n').append(a.getContents());
                }
            }
            return b.toString();
        }
    }

    int maiorNumeroGeral() {
        return amb.s.numeracao().consultar(adm, Escopo.geral(2026)).maiorAtribuido();
    }

    @Test
    void sobreposicaoExigeConfirmacaoERegistraNaAuditoria() throws Exception {
        Path pdf = pdfComConteudoNoCanto();
        Rascunho r = rascunho(pdf);
        var previa = rascunhos.previa(adm, r.id());
        assertEquals(List.of(2), previa.sobreposicao().paginas());
        assertEquals(FormaDeEntrega.SELO, previa.forma());
        assertEquals(0, maiorNumeroGeral());
        var alerta = assertThrows(SobreposicaoAConfirmar.class, () -> amb.s.materias().protocolar(adm, r.id()));
        assertEquals(0, maiorNumeroGeral());
        assertTrue(amb.s.materias().listar(adm, 2026).isEmpty());
        assertEquals(gestormaterias.dominio.rascunhos.EstadoRascunho.ABERTO,
                rascunhos.buscar(adm, r.id()).orElseThrow().estado());

        // Alterar a rotação invalida a confirmação antiga, mesmo se a página conflitante for a mesma.
        var cfg = ConfiguracaoDoSelo.PADRAO.comAjuste(2, new PosicaoDoSelo(3, 180, 100));
        rascunhos.definirSelo(adm, r.id(), cfg);
        var novo = assertThrows(SobreposicaoAConfirmar.class,
                () -> amb.s.materias().protocolar(adm, r.id(), Set.of(), alerta.sobreposicao()));
        assertEquals(List.of(2), novo.sobreposicao().paginas());
        Materia m = amb.s.materias().protocolar(adm, r.id(), Set.of(), novo.sobreposicao());
        assertEquals("001/2026", m.vigente().protocoloGeral());
        assertEquals("páginas 2", amb.s.auditoria().listar(adm,
                FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA, m.id())).getFirst().depois()
                        .get("sobreposição do selo confirmada"));
    }

    @Test
    void corrigirPosicaoEmPaginaOcupadaExigeConfirmacaoEPermiteReposicionar() throws Exception {
        Rascunho r = rascunho(pdfComConteudoNoCanto());
        var livre = ConfiguracaoDoSelo.PADRAO.comAjuste(2, new PosicaoDoSelo(9, 0, 100));
        rascunhos.definirSelo(adm, r.id(), livre);
        assertNull(rascunhos.previa(adm, r.id()).sobreposicao());
        Materia m = amb.s.materias().protocolar(adm, r.id());
        var pedido = Correcao.motivo("ajuste de selo").selo(ConfiguracaoDoSelo.PADRAO).montar();
        var alerta = assertThrows(SobreposicaoAConfirmar.class,
                () -> amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(), pedido));
        assertEquals(1, amb.s.materias().buscar(adm, m.id()).orElseThrow().versoes().size());
        Materia corrigida = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(), pedido, alerta.sobreposicao());
        assertEquals(2, corrigida.vigente().versao());
        assertEquals("páginas 2", amb.s.auditoria().listar(adm,
                FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA, m.id())).getFirst().depois()
                        .get("sobreposição do selo confirmada"));
    }

    private Path pdfComConteudoNoCanto() throws Exception {
        Path pdf = pasta.resolve("Conteudo.pdf");
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4));
            var pagina = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4);
            doc.addPage(pagina);
            try (var cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, pagina)) {
                cs.addRect(400, 790, 100, 15);
                cs.fill();
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    @Test
    void pdfSemAssinaturaRecebeSeloPreservandoOOriginal() throws Exception {
        Path pdf = Pdfs.criar(pasta.resolve("Projeto.pdf"), 2, "Projeto ficticio");
        VersaoDaMateria v = protocolar(pdf).vigente();

        assertEquals(FormaDeEntrega.SELO, v.formaDeEntrega());
        assertEquals(ConfiguracaoDoSelo.PADRAO, v.selo());
        byte[] original = Files.readAllBytes(arquivo(v.documentoOriginal()));
        byte[] selado = Files.readAllBytes(arquivo(v.documentoProtocolado()));
        assertArrayEquals(original, Arrays.copyOf(selado, original.length));
        String t = texto(arquivo(v.documentoProtocolado()));
        assertTrue(t.contains("PROTOCOLO GERAL Nº 001/2026 | PL 001/2026 | 15/12/2026 10:15"), t);

        EventoDeAuditoria ev = amb.s.auditoria().listar(adm, FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA,
                protocolar(Pdfs.criar(pasta.resolve("Outro.pdf"), 1, "outro")).id())).getFirst();
        assertTrue(ev.depois().get("PDF protocolado").startsWith("PDF com selo (SHA-256 "));
        assertTrue(ev.depois().get("modelo ou aparência do selo").equals("Institucional"));
    }

    @Test
    @DisplayName("PDF assinado não é alterado: recebe comprovante separado (§4, APROVADO)")
    void pdfAssinadoRecebeComprovante() throws Exception {
        Path pdf = Pdfs.assinado(pasta.resolve("Assinado.pdf"), "Requerimento ficticio", 2);
        byte[] antes = Files.readAllBytes(pdf);
        VersaoDaMateria v = protocolar(pdf).vigente();

        assertEquals(FormaDeEntrega.COMPROVANTE, v.formaDeEntrega());
        assertNull(v.selo());
        assertArrayEquals(antes, Files.readAllBytes(arquivo(v.documentoOriginal())));
        String t = texto(arquivo(v.documentoProtocolado())).replaceAll("\\s+", "");
        assertTrue(t.contains("COMPROVANTEDEPROTOCOLO"));
        assertTrue(t.contains(v.documentoOriginal()), "o comprovante identifica o PDF pelo SHA-256");
        assertTrue(t.contains("PL001/2026"));
    }

    @Test
    void configuracaoDoSeloNoRascunhoEPrevia() throws Exception {
        Rascunho r = rascunho(Pdfs.criar(pasta.resolve("Projeto.pdf"), 2, "Projeto ficticio"));
        ConfiguracaoDoSelo cfg = new ConfiguracaoDoSelo(ModeloDeSelo.MINIMALISTA, PosicaoDoSelo.ler("9:0:80"), null)
                .comAjuste(2, PosicaoDoSelo.ler("4:90"));
        rascunhos.definirSelo(adm, r.id(), cfg);
        assertEquals(cfg, rascunhos.buscar(adm, r.id()).orElseThrow().selo());
        assertThrows(ErroDeDominio.class, () -> rascunhos.definirSelo(adm, r.id(), cfg.comAjuste(3, PosicaoDoSelo.PADRAO)));

        Path previa = rascunhos.previa(adm, r.id()).arquivo();
        assertTrue(texto(previa).contains("Protocolo 000/2026 (prévia)  ·  PL 000/2026"), texto(previa));
        assertEquals(0, maiorNumeroGeral(), "prévia não consome número");

        VersaoDaMateria v = amb.s.materias().protocolar(adm, r.id()).vigente();
        assertEquals(cfg, v.selo());
    }

    @Test
    void seloQueNaoCabeImpedeOProtocoloSemConsumirNumero() {
        Rascunho r = rascunho(Pdfs.misto(pasta.resolve("Misto.pdf")));
        rascunhos.definirSelo(adm, r.id(), ConfiguracaoDoSelo.PADRAO.comAjuste(3, new PosicaoDoSelo(6, 90, 200)));
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id()));
        assertTrue(e.getMessage().contains("não cabe na página 3"));
        assertEquals(0, maiorNumeroGeral());
        rascunhos.definirSelo(adm, r.id(), ConfiguracaoDoSelo.PADRAO);
        assertEquals("PL 001/2026", amb.s.materias().protocolar(adm, r.id()).vigente().identificacao());
    }

    @Test
    @DisplayName("correção do selo cria versão nova, regenerada a partir do original")
    void corrigirPosicaoEAparencia() throws Exception {
        Materia m = protocolar(Pdfs.criar(pasta.resolve("Projeto.pdf"), 1, "Projeto ficticio"));
        VersaoDaMateria v1 = m.vigente();

        Materia c = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("selo sobre o texto")
                .selo(v1.selo().comPadrao(PosicaoDoSelo.ler("7"))).montar());
        VersaoDaMateria v2 = c.vigente();
        assertEquals(Set.of(CampoCorrigivel.POSICAO_SELO), v2.camposAlterados());
        assertNotEquals(v1.documentoProtocolado(), v2.documentoProtocolado());
        assertTrue(Files.exists(arquivo(v1.documentoProtocolado())), "o PDF da versão 1 continua guardado");
        byte[] original = Files.readAllBytes(arquivo(v1.documentoOriginal()));
        byte[] novo = Files.readAllBytes(arquivo(v2.documentoProtocolado()));
        assertArrayEquals(original, Arrays.copyOf(novo, original.length), "regenerado do original, sem selo anterior");
        try (PDDocument doc = Loader.loadPDF(arquivo(v2.documentoProtocolado()).toFile())) {
            assertEquals(1, doc.getPage(0).getAnnotations().size(), "um selo só");
        }

        VersaoDaMateria v3 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("padrão novo")
                .selo(v2.selo().comModelo(ModeloDeSelo.COMPACTO_EM_LINHA)).montar()).vigente();
        assertEquals(Set.of(CampoCorrigivel.APARENCIA_SELO), v3.camposAlterados());

        assertEquals("a correção não altera nenhum campo", assertThrows(ErroDeDominio.class,
                () -> amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                        Correcao.motivo("nada").selo(v3.selo()).montar())).getMessage());
    }

    @Test
    void corrigirNumeroOuTipoAtualizaOSelo() throws Exception {
        Materia m = protocolar(Pdfs.criar(pasta.resolve("Projeto.pdf"), 1, "Projeto ficticio"));
        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("tipo errado").tipo(req).montar()).vigente();
        assertEquals("REQ 001/2026", v2.identificacao());
        assertTrue(texto(arquivo(v2.documentoProtocolado())).contains("REQ 001/2026"));
        assertEquals(v2.documentoOriginal(), m.vigente().documentoOriginal());
    }

    @Test
    void comprovanteNaoAceitaSeloEPdfTrocadoMudaAFormaDeEntrega() {
        Materia assinada = protocolar(Pdfs.assinado(pasta.resolve("Assinado.pdf"), "assinado", null));
        assertTrue(assertThrows(ErroDeDominio.class, () -> amb.s.materias().corrigir(adm, Ambiente.SENHA,
                assinada.id(), Correcao.motivo("x").selo(ConfiguracaoDoSelo.PADRAO).montar()))
                .getMessage().contains("não pode ser aplicado sem comprometer a assinatura"));

        Materia comum = protocolar(Pdfs.criar(pasta.resolve("Comum.pdf"), 1, "comum"));
        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, comum.id(),
                Correcao.motivo("chegou a versão assinada")
                        .pdfOriginal(Pdfs.assinado(pasta.resolve("Comum assinado.pdf"), "comum assinado", 1)).montar())
                .vigente();
        assertEquals(Set.of(CampoCorrigivel.PDF_ORIGINAL), v2.camposAlterados());
        assertEquals(FormaDeEntrega.COMPROVANTE, v2.formaDeEntrega());
        assertNull(v2.selo());
    }

    @Test
    @DisplayName("o PDF com selo de matéria vigente também é bloqueado na importação (§8)")
    void pdfProtocoladoTambemEhDuplicidade() throws Exception {
        VersaoDaMateria v = protocolar(Pdfs.criar(pasta.resolve("Projeto.pdf"), 1, "Projeto ficticio")).vigente();
        Path baixado = pasta.resolve("baixado do portal.pdf");
        Files.copy(arquivo(v.documentoProtocolado()), baixado);
        assertThrows(DocumentoDuplicado.class, () -> rascunhos.importar(adm, baixado));
    }

    @Test
    @DisplayName("matéria com PDF protocolada antes do selo passa a ter PDF protocolado na correção")
    void materiaAnteriorAoSelo() throws Exception {
        VersaoDaMateria v = protocolar(Pdfs.criar(pasta.resolve("Antigo.pdf"), 1, "antigo")).vigente();
        // Simula o estado gravado pela versão anterior do aplicativo (migração V6, sem V8).
        try (var c = amb.banco.conectar(); var st = c.createStatement()) {
            st.execute("DROP TRIGGER tg_materia_versoes_imutaveis");
            st.executeUpdate("UPDATE materia_versoes SET documento_protocolado = NULL, forma_entrega = NULL, selo = NULL");
        }
        Materia antiga = amb.s.materias().listar(adm, 2026).getFirst();
        assertNull(antiga.vigente().documentoProtocolado());

        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, antiga.id(),
                Correcao.motivo("gerar o selo").selo(ConfiguracaoDoSelo.PADRAO).montar()).vigente();
        assertEquals(Set.of(CampoCorrigivel.APARENCIA_SELO, CampoCorrigivel.POSICAO_SELO), v2.camposAlterados());
        assertEquals(FormaDeEntrega.SELO, v2.formaDeEntrega());
        assertEquals(v.documentoOriginal(), v2.documentoOriginal());
        assertTrue(texto(arquivo(v2.documentoProtocolado())).contains("PL 001/2026"));
    }

    // ------------------------------------------------------------------ PDF assinado (DSS)

    static final org.apache.pdfbox.pdmodel.common.PDRectangle CANTO =
            new org.apache.pdfbox.pdmodel.common.PDRectangle(380, 760, 190, 60);

    String ultimoMotivo(Materia m) {
        return amb.s.auditoria().listar(adm, FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA, m.id())).getFirst()
                .depois().get("selo não aplicado");
    }

    @Test
    @DisplayName("PDF com assinatura de aprovação recebe o selo quando a validação o aceita (§4)")
    void assinadoCompativelRecebeSelo() throws Exception {
        Path pdf = Pdfs.assinadoDeVerdade(pasta.resolve("Gov.pdf"), "assinado gov", null, null);
        Materia m = protocolar(pdf);
        VersaoDaMateria v = m.vigente();
        assertEquals(FormaDeEntrega.SELO, v.formaDeEntrega());
        byte[] original = Files.readAllBytes(pdf);
        assertArrayEquals(original, Arrays.copyOf(Files.readAllBytes(arquivo(v.documentoProtocolado())), original.length));
        assertNull(ultimoMotivo(m));

        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("ementa").ementa("Outra ementa").montar()).vigente();
        assertEquals(FormaDeEntrega.SELO, v2.formaDeEntrega(), "a correção revalida e mantém o selo");
    }

    @Test
    void certificacaoP2RecebeComprovanteComOMotivo() throws Exception {
        Materia m = protocolar(Pdfs.assinadoDeVerdade(pasta.resolve("P2.pdf"), "p2", 2, null));
        assertEquals(FormaDeEntrega.COMPROVANTE, m.vigente().formaDeEntrega());
        assertTrue(ultimoMotivo(m).contains("DocMDP P2"));
        assertTrue(texto(arquivo(m.vigente().documentoProtocolado())).replaceAll("\\s+", " ").contains("DocMDP P2"));
    }

    @Test
    @DisplayName("PDF alterado depois de assinado recebe comprovante; correção de ementa não tenta o selo")
    void assinaturaQueNaoConfereRecebeComprovante() {
        Materia m = protocolar(Pdfs.adulterar(Pdfs.assinadoDeVerdade(pasta.resolve("Alterado.pdf"), "alterado", null, null)));
        assertEquals(FormaDeEntrega.COMPROVANTE, m.vigente().formaDeEntrega());
        assertTrue(ultimoMotivo(m).contains("não confere já no PDF recebido"), ultimoMotivo(m));

        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("ementa").ementa("Nova ementa").montar()).vigente();
        assertEquals(Set.of(CampoCorrigivel.EMENTA), v2.camposAlterados());
        assertEquals(FormaDeEntrega.COMPROVANTE, v2.formaDeEntrega());
    }

    @Test
    @DisplayName("selo sobre a marca visível da assinatura: protocolo recusado sem consumir número")
    void seloSobreAMarcaVisivel() throws Exception {
        Rascunho r = rascunho(Pdfs.assinadoDeVerdade(pasta.resolve("Visivel.pdf"), "visivel", null, CANTO));
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> rascunhos.previa(adm, r.id()));
        assertTrue(e.getMessage().contains("página 1"), e.getMessage());
        ErroDeDominio bloqueio = assertThrows(ErroDeDominio.class, () -> amb.s.materias().protocolar(adm, r.id(),
                Set.of(), new gestormaterias.aplicacao.documentos.SobreposicaoDoSelo(r.documentoHash(),
                        ConfiguracaoDoSelo.PADRAO, 75, 15, List.of(1))));
        assertTrue(!(bloqueio instanceof SobreposicaoAConfirmar), "assinatura continua sendo bloqueio, não alerta");
        assertEquals(0, maiorNumeroGeral());

        rascunhos.definirSelo(adm, r.id(), ConfiguracaoDoSelo.PADRAO.comPadrao(PosicaoDoSelo.ler("9")));
        assertEquals(FormaDeEntrega.SELO, rascunhos.previa(adm, r.id()).forma());
        assertEquals(FormaDeEntrega.SELO, amb.s.materias().protocolar(adm, r.id()).vigente().formaDeEntrega());
    }
}
