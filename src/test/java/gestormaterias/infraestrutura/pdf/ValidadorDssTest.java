package gestormaterias.infraestrutura.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.selo.AvaliacaoDoSelo;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Decisão do selo em PDF assinado com assinaturas reais de teste (§4; poc/RELATORIO.md). */
class ValidadorDssTest {
    static final ConteudoDoSelo CONTEUDO = new ConteudoDoSelo("001/2026", "PL 001/2026", "15/12/2026 10:15");
    /** Retângulo no canto superior direito de uma A4: onde o selo padrão é colocado. */
    static final PDRectangle CANTO = new PDRectangle(380, 760, 190, 60);

    final ValidadorDss validador = new ValidadorDss();
    final GeradorDeSeloPdfBox gerador = new GeradorDeSeloPdfBox();

    @TempDir
    Path pasta;

    AvaliacaoDoSelo selarEAvaliar(Path original, String posicao) {
        Path selado = pasta.resolve("selado-" + original.getFileName());
        gerador.selar(original, selado, new ConfiguracaoDoSelo(ModeloDeSelo.INSTITUCIONAL, PosicaoDoSelo.ler(posicao), null),
                CONTEUDO);
        return validador.avaliar(original, selado);
    }

    @Test
    void aprovacaoSemDocMdpAceitaOSelo() {
        AvaliacaoDoSelo a = selarEAvaliar(Pdfs.assinadoDeVerdade(pasta.resolve("a.pdf"), "aprovacao", null, null), "3");
        assertTrue(a.aceita(), a.motivo());
    }

    @Test
    void certificacaoP3AceitaOSelo() {
        AvaliacaoDoSelo a = selarEAvaliar(Pdfs.assinadoDeVerdade(pasta.resolve("p3.pdf"), "p3", 3, null), "3");
        assertTrue(a.aceita(), a.motivo());
    }

    @Test
    void certificacaoP1EP2RecusamOSelo() {
        AvaliacaoDoSelo p1 = selarEAvaliar(Pdfs.assinadoDeVerdade(pasta.resolve("p1.pdf"), "p1", 1, null), "3");
        AvaliacaoDoSelo p2 = selarEAvaliar(Pdfs.assinadoDeVerdade(pasta.resolve("p2.pdf"), "p2", 2, null), "3");
        assertFalse(p1.aceita());
        assertTrue(p1.motivo().contains("P1"), p1.motivo());
        assertFalse(p2.aceita());
        assertTrue(p2.motivo().contains("P2"), p2.motivo());
    }

    @Test
    void duasAssinaturasDeAprovacaoAceitamOSelo() {
        Path pdf = Pdfs.assinadoDeVerdade(pasta.resolve("duas.pdf"), "duas", null, null);
        Pdfs.assinarDeNovo(pdf, null, null);
        AvaliacaoDoSelo a = selarEAvaliar(pdf, "3");
        assertTrue(a.aceita(), a.motivo());
    }

    @Test
    void seloSobreAMarcaVisivelDaAssinaturaERecusadoComAPagina() {
        Path pdf = Pdfs.assinadoDeVerdade(pasta.resolve("visivel.pdf"), "visivel", null, CANTO);
        AvaliacaoDoSelo a = selarEAvaliar(pdf, "3");
        assertFalse(a.aceita());
        assertEquals(List.of(1), a.paginasSobrepostas());
        AvaliacaoDoSelo b = selarEAvaliar(pdf, "9");
        assertTrue(b.aceita(), b.motivo());
    }

    @Test
    void pdfAlteradoDepoisDeAssinadoERecusado() {
        Path pdf = Pdfs.adulterar(Pdfs.assinadoDeVerdade(pasta.resolve("alterado.pdf"), "alterado", null, null));
        AvaliacaoDoSelo a = selarEAvaliar(pdf, "3");
        assertFalse(a.aceita());
        assertTrue(a.motivo().contains("já no PDF recebido"), a.motivo());
    }

    @Test
    void assinaturaFicticiaERecusada() {
        AvaliacaoDoSelo a = selarEAvaliar(Pdfs.assinado(pasta.resolve("ficticia.pdf"), "ficticia", null), "3");
        assertFalse(a.aceita(), "conteúdo criptográfico vazio não é assinatura válida");
    }

    @Test
    void alteracaoDoConteudoNaoEAceita() throws Exception {
        Path original = Pdfs.assinadoDeVerdade(pasta.resolve("conteudo.pdf"), "conteudo", null, null);
        Path alterado = pasta.resolve("conteudo-alterado.pdf");
        try (PDDocument doc = Loader.loadPDF(original.toFile())) {
            var pagina = doc.getPage(0);
            try (PDPageContentStream cs = new PDPageContentStream(doc, pagina, PDPageContentStream.AppendMode.APPEND, true)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(72, 700);
                cs.showText("texto acrescentado depois da assinatura");
                cs.endText();
            }
            pagina.getCOSObject().setNeedToBeUpdated(true);
            try (var out = java.nio.file.Files.newOutputStream(alterado)) {
                doc.saveIncremental(out);
            }
        }
        AvaliacaoDoSelo a = validador.avaliar(original, alterado);
        assertFalse(a.aceita());
    }

    @Test
    void arquivoQueNaoEPdfDaResultadoInconclusivo() throws Exception {
        Path lixo = java.nio.file.Files.writeString(pasta.resolve("lixo.pdf"), "não é pdf");
        AvaliacaoDoSelo a = validador.avaliar(lixo, lixo);
        assertFalse(a.aceita());
    }
}
