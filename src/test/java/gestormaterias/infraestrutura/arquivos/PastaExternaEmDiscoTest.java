package gestormaterias.infraestrutura.arquivos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PastaExternaEmDiscoTest {
    final PastaExternaEmDisco pasta = new PastaExternaEmDisco();

    @TempDir
    Path dir;

    static String sha(byte[] b) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
    }

    @Test
    void gravaComSubpastasESubstitui() throws Exception {
        Path origem = Files.writeString(dir.resolve("origem.pdf"), "um");
        Path raiz = Files.createDirectory(dir.resolve("externa"));
        pasta.gravar(raiz, "2026/Projeto de Lei/PL 001-2026.pdf", origem, sha("um".getBytes()));
        Path destino = raiz.resolve("2026/Projeto de Lei/PL 001-2026.pdf");
        assertEquals("um", Files.readString(destino));
        assertEquals(sha("um".getBytes()), pasta.sha256(raiz, "2026/Projeto de Lei/PL 001-2026.pdf").orElseThrow());

        Files.writeString(origem, "dois");
        pasta.gravar(raiz, "2026/Projeto de Lei/PL 001-2026.pdf", origem, sha("dois".getBytes()));
        assertEquals("dois", Files.readString(destino));
        try (var l = Files.list(destino.getParent())) {
            assertEquals(1, l.count(), "nenhum temporário sobra");
        }
    }

    @Test
    void recusaCopiaComHashDiferenteSemTocarNoDestino() throws Exception {
        Path origem = Files.writeString(dir.resolve("origem.pdf"), "corrompido");
        Path raiz = Files.createDirectory(dir.resolve("externa"));
        Files.createDirectories(raiz.resolve("2026"));
        Files.writeString(raiz.resolve("2026/a.pdf"), "anterior");
        assertThrows(IllegalStateException.class, () -> pasta.gravar(raiz, "2026/a.pdf", origem, sha("esperado".getBytes())));
        assertEquals("anterior", Files.readString(raiz.resolve("2026/a.pdf")));
        try (var l = Files.list(raiz.resolve("2026"))) {
            assertEquals(1, l.count());
        }
    }

    @Test
    void naoRecriaPastaAusente() throws Exception {
        Path origem = Files.writeString(dir.resolve("origem.pdf"), "um");
        Path raiz = dir.resolve("desconectada");
        assertFalse(pasta.disponivel(raiz));
        assertThrows(IllegalStateException.class, () -> pasta.gravar(raiz, "2026/a.pdf", origem, sha("um".getBytes())));
        assertFalse(Files.exists(raiz));
    }

    @Test
    void afastaSemApagar() throws Exception {
        Path raiz = Files.createDirectory(dir.resolve("externa"));
        Files.writeString(raiz.resolve("PL 001-2026.pdf"), "a");
        Files.writeString(raiz.resolve("PL 001-2026 (arquivo anterior).pdf"), "b");
        assertEquals("PL 001-2026 (arquivo anterior 2).pdf", pasta.afastar(raiz, "PL 001-2026.pdf"));
        assertFalse(Files.exists(raiz.resolve("PL 001-2026.pdf")));
        assertEquals("a", Files.readString(raiz.resolve("PL 001-2026 (arquivo anterior 2).pdf")));
        assertEquals("b", Files.readString(raiz.resolve("PL 001-2026 (arquivo anterior).pdf")));
    }

    @Test
    void caminhosNaoEscapamDaPasta() {
        Path raiz = dir.resolve("externa");
        for (String c : new String[] {"../fora.pdf", "2026/../../fora.pdf", "", "a//b.pdf", "C:/x.pdf", "a\\..\\b"}) {
            assertThrows(IllegalArgumentException.class, () -> pasta.resolver(raiz, c), c);
        }
        assertTrue(pasta.resolver(raiz, "2026/a.pdf").startsWith(raiz));
    }

    @Test
    void pastaUtilizavel() throws Exception {
        assertThrows(ErroDeDominio.class, () -> pasta.exigirPastaUtilizavel(Path.of("relativa")));
        assertThrows(ErroDeDominio.class, () -> pasta.exigirPastaUtilizavel(dir.resolve("nao-existe")));
        pasta.exigirPastaUtilizavel(dir);
        try (var l = Files.list(dir)) {
            assertEquals(0, l.count(), "o arquivo de teste é apagado");
        }
    }
}
