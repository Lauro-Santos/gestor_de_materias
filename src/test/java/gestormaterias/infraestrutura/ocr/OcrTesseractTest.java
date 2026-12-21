package gestormaterias.infraestrutura.ocr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import gestormaterias.dominio.documentos.PaginaReconhecida;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * OCR real com o Tesseract. Precisa da biblioteca (no Windows vem com o Tess4J; no Linux,
 * pacote libtesseract5): sem ela, os testes que reconhecem texto são pulados, e isso aparece no
 * relatório dos testes.
 */
class OcrTesseractTest {
    static final String PAGINA = """
            PROJETO DE LEI FICTÍCIO DE TESTE
            Denomina Praça das Flores o logradouro público
            situado no bairro Jardim Esperança.
            Art. 1º Esta lei entra em vigor na data de sua publicação.""";

    @TempDir
    Path pasta;

    OcrTesseract ocr() {
        OcrTesseract o = new OcrTesseract(pasta.resolve("ocr"));
        assumeTrue(o.indisponivel().isEmpty(), () -> "OCR indisponível: " + o.indisponivel().orElse(""));
        return o;
    }

    @Test
    void reconheceOTextoDePaginaDigitalizada() {
        Path pdf = Pdfs.digitalizado(pasta.resolve("d.pdf"), PAGINA, null);
        List<PaginaReconhecida> r = ocr().reconhecer(pdf, List.of(1, 2));
        assertEquals(List.of(1, 2), r.stream().map(PaginaReconhecida::pagina).toList());
        String texto = TextoDoPdf.normalizar(r.get(0).texto());
        for (String trecho : List.of("PROJETO DE LEI", "Denomina Praça das Flores o logradouro público",
                "Jardim Esperança", "entra em vigor na data de sua publicação")) {
            assertTrue(texto.contains(trecho), () -> "faltou \"" + trecho + "\" em:\n" + texto);
        }
        assertTrue(r.get(0).confianca() >= 70, () -> "confiança " + r.get(0).confianca());
        assertEquals("", r.get(1).texto().strip(), "página em branco");
    }

    @Test
    void paginaInexistenteERecusada() {
        Path pdf = Pdfs.digitalizado(pasta.resolve("d.pdf"), PAGINA);
        OcrTesseract o = ocr();
        assertThrows(IllegalArgumentException.class, () -> o.reconhecer(pdf, List.of(2)));
    }

    @Test
    void copiaOModeloDePortuguesEConfereOSha256() throws Exception {
        ocr();
        Path modelo = pasta.resolve("ocr/tessdata/por.traineddata");
        assertEquals(OcrTesseract.SHA256_DO_IDIOMA, sha256(modelo));
        Files.writeString(modelo, "corrompido");
        assertTrue(new OcrTesseract(pasta.resolve("ocr")).indisponivel().isEmpty());
        assertEquals(OcrTesseract.SHA256_DO_IDIOMA, sha256(modelo), "o modelo corrompido é substituído");
    }

    static String sha256(Path p) throws Exception {
        return java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
    }
}
