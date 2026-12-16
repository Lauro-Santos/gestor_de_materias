package gestormaterias.infraestrutura.arquivos;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.dominio.documentos.PdfInvalido;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArmazemEmPastaTest {
    @TempDir
    Path pasta;

    ArmazemEmPasta armazem;
    Path origem;

    @BeforeEach
    void preparar() {
        armazem = new ArmazemEmPasta(pasta.resolve("documentos"), 1024 * 1024);
        origem = Pdfs.criar(pasta.resolve("entrada.pdf"), 2, "Documento ficticio");
    }

    @Test
    void guardaPeloSha256SemAlterarOConteudo() throws Exception {
        byte[] bytes = Files.readAllBytes(origem);
        String esperado = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));

        Recebido r = armazem.receber(origem);
        assertEquals(esperado, r.hash());
        assertEquals(bytes.length, r.tamanho());
        armazem.promover(r);

        Path guardado = armazem.caminho(esperado);
        assertEquals(pasta.resolve("documentos").resolve(esperado.substring(0, 2)).resolve(esperado + ".pdf"), guardado);
        assertArrayEquals(bytes, Files.readAllBytes(guardado));
        if (Files.getFileStore(guardado).supportsFileAttributeView("posix")) {
            assertFalse(Files.getPosixFilePermissions(guardado).contains(PosixFilePermission.OWNER_WRITE),
                    "o arquivo guardado fica somente leitura");
        }
        assertFalse(Files.exists(r.temporario()));
        armazem.conferir(esperado);
    }

    @Test
    void mesmoConteudoEhGuardadoUmaVez() throws Exception {
        Recebido a = armazem.receber(origem);
        armazem.promover(a);
        Recebido b = armazem.receber(origem);
        armazem.promover(b);
        assertEquals(a.hash(), b.hash());
        assertFalse(Files.exists(b.temporario()));
        try (Stream<Path> s = Files.walk(pasta.resolve("documentos"))) {
            assertEquals(1, s.filter(p -> p.toString().endsWith(".pdf")).count());
        }
    }

    @Test
    void conferirDetectaArquivoAlteradoOuAusente() throws Exception {
        Recebido r = armazem.receber(origem);
        armazem.promover(r);
        Path guardado = armazem.caminho(r.hash());
        guardado.toFile().setWritable(true);
        Files.write(guardado, new byte[] {'%', 'P', 'D', 'F'});
        assertTrue(assertThrows(IllegalStateException.class, () -> armazem.conferir(r.hash()))
                .getMessage().contains("alterado"));
        Files.delete(guardado);
        assertTrue(assertThrows(IllegalStateException.class, () -> armazem.conferir(r.hash()))
                .getMessage().contains("não foi encontrado"));
    }

    @Test
    void recusaArquivoAusenteVazioOuGrandeDemaisSemDeixarSobras() throws Exception {
        assertThrows(PdfInvalido.class, () -> armazem.receber(pasta.resolve("nao-existe.pdf")));
        Path vazio = Files.createFile(pasta.resolve("vazio.pdf"));
        assertEquals("o arquivo está vazio", assertThrows(PdfInvalido.class, () -> armazem.receber(vazio)).getMessage());
        Path grande = Pdfs.escrever(pasta.resolve("grande.pdf"), new byte[1024 * 1024 + 1]);
        assertTrue(assertThrows(PdfInvalido.class, () -> armazem.receber(grande)).getMessage().contains("tamanho máximo"));
        try (Stream<Path> s = Files.list(pasta.resolve("documentos").resolve("tmp"))) {
            assertEquals(0, s.count());
        }
    }

    @Test
    void descartarELimparTemporarios() {
        Recebido a = armazem.receber(origem);
        armazem.descartar(a);
        assertFalse(Files.exists(a.temporario()));
        armazem.receber(origem);
        armazem.receber(origem);
        assertEquals(2, armazem.limparTemporarios());
    }
}
