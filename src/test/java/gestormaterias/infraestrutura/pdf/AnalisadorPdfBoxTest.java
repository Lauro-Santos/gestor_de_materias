package gestormaterias.infraestrutura.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnalisadorPdfBoxTest {
    final AnalisadorPdfBox analisador = new AnalisadorPdfBox();

    @TempDir
    Path pasta;

    @Test
    void contaPaginasDePdfSemAssinatura() {
        AnaliseDePdf a = analisador.analisar(Pdfs.criar(pasta.resolve("a.pdf"), 3, "Projeto ficticio"));
        assertEquals(3, a.paginas());
        assertEquals(0, a.assinaturas());
        assertNull(a.docMdp());
        assertFalse(a.protegido());
    }

    @Test
    void contaAssinaturaSemCertificacao() {
        AnaliseDePdf a = analisador.analisar(Pdfs.assinado(pasta.resolve("a.pdf"), "assinado", null));
        assertEquals(1, a.paginas());
        assertEquals(1, a.assinaturas());
        assertNull(a.docMdp());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void leNivelDaAssinaturaCertificadora(int p) {
        AnaliseDePdf a = analisador.analisar(Pdfs.assinado(pasta.resolve("a.pdf"), "certificado", p));
        assertEquals(1, a.assinaturas());
        assertEquals(p, a.docMdp());
    }

    @Test
    void naoAlteraOArquivo() throws Exception {
        Path arq = Pdfs.assinado(pasta.resolve("a.pdf"), "assinado", 2);
        byte[] antes = java.nio.file.Files.readAllBytes(arq);
        analisador.analisar(arq);
        assertTrue(Arrays.equals(antes, java.nio.file.Files.readAllBytes(arq)));
    }

    @Test
    void recusaArquivoQueNaoEhPdf() {
        Path arq = Pdfs.escrever(pasta.resolve("nota.pdf"), "apenas texto".getBytes(StandardCharsets.UTF_8));
        PdfInvalido e = assertThrows(PdfInvalido.class, () -> analisador.analisar(arq));
        assertEquals("o arquivo não é um PDF", e.getMessage());
    }

    @Test
    void recusaPdfDanificado() {
        Path arq = Pdfs.escrever(pasta.resolve("ruim.pdf"), "%PDF-1.7\nlixo sem objetos\n".getBytes(StandardCharsets.UTF_8));
        assertThrows(PdfInvalido.class, () -> analisador.analisar(arq));
    }

    @Test
    void recusaPdfComSenhaDeAbertura() {
        Path arq = Pdfs.protegido(pasta.resolve("senha.pdf"), "secreto", "abrir123");
        PdfInvalido e = assertThrows(PdfInvalido.class, () -> analisador.analisar(arq));
        assertTrue(e.getMessage().contains("senha de abertura"), e.getMessage());
    }

    @Test
    void aceitaPdfProtegidoSemSenhaDeAbertura() {
        AnaliseDePdf a = analisador.analisar(Pdfs.protegido(pasta.resolve("restrito.pdf"), "restrito", ""));
        assertEquals(1, a.paginas());
        assertTrue(a.protegido());
    }

    @Test
    void leOTextoDeCadaPagina() {
        Path pdf = Pdfs.comTexto(pasta.resolve("t.pdf"), "Dispõe sobre a praça\nArt. 1º Fica denominada", null,
                "Sala das Sessões");
        java.util.List<String> paginas = analisador.textoPorPagina(pdf);
        assertEquals(3, paginas.size());
        assertEquals("Dispõe sobre a praça\nArt. 1º Fica denominada", paginas.get(0).strip());
        assertEquals("", paginas.get(1).strip(), "página só com desenho (como digitalizada): sem texto");
        assertEquals("Sala das Sessões", paginas.get(2).strip());
    }

    @Test
    void textoDePdfComSenhaDeAberturaERecusado() {
        Path pdf = Pdfs.protegido(pasta.resolve("p.pdf"), "Projeto ficticio", "abre-te");
        assertThrows(PdfInvalido.class, () -> analisador.textoPorPagina(pdf));
        assertThrows(PdfInvalido.class, () -> analisador.textoPorPagina(
                Pdfs.escrever(pasta.resolve("x.pdf"), "%PDF-1.7 quebrado".getBytes(StandardCharsets.US_ASCII))));
    }
}
