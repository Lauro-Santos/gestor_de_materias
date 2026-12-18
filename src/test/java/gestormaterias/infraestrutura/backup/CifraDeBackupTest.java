package gestormaterias.infraestrutura.backup;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.infraestrutura.backup.CifraDeBackup.Cabecalho;
import gestormaterias.infraestrutura.backup.CifraDeBackup.Chave;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Formato cifrado dos backups: ida e volta, e cada forma de adulteração detectada. */
class CifraDeBackupTest {
    static final Argon2idSenhas.Parametros LEVE = new Argon2idSenhas.Parametros(64, 1, 1);
    static final String SENHA = "frase longa de teste";
    static final int S = CifraDeBackup.SEGMENTO;
    static final int CAB = CifraDeBackup.TAMANHO_DO_CABECALHO;
    static final int SEG_CIFRADO = S + 16;

    final SecureRandom aleatorio = new SecureRandom();
    final Chave chave = Chave.nova(SENHA, LEVE, aleatorio);

    byte[] cifrar(byte[] claro) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (OutputStream out = CifraDeBackup.cifrar(b, chave, aleatorio)) {
            // escreve em pedaços de tamanhos variados
            Random r = new Random(1);
            int pos = 0;
            while (pos < claro.length) {
                int n = Math.min(claro.length - pos, 1 + r.nextInt(300_000));
                out.write(claro, pos, n);
                pos += n;
            }
        }
        return b.toByteArray();
    }

    byte[] decifrar(byte[] cifrado, Chave k) throws IOException {
        InputStream in = new ByteArrayInputStream(cifrado);
        Cabecalho c = CifraDeBackup.lerCabecalho(in);
        try (InputStream d = CifraDeBackup.decifrar(in, c, k)) {
            return d.readAllBytes();
        }
    }

    static byte[] dados(int n) {
        byte[] b = new byte[n];
        new Random(n).nextBytes(b);
        return b;
    }

    @Test
    void idaEVoltaEmVariosTamanhos() throws IOException {
        for (int n : new int[] {0, 1, S - 1, S, S + 1, 2 * S, 2 * S + 12345}) {
            byte[] claro = dados(n);
            byte[] cifrado = cifrar(claro);
            int segmentos = Math.max(1, (n + S - 1) / S); // sempre há o último, mesmo vazio
            assertEquals(CAB + n + 16L * segmentos, cifrado.length, "tamanho " + n);
            assertArrayEquals(claro, decifrar(cifrado, chave), "tamanho " + n);
        }
    }

    @Test
    void senhaCertaAbreESenhaErradaNao() throws IOException {
        byte[] cifrado = cifrar(dados(10));
        Cabecalho c = CifraDeBackup.lerCabecalho(new ByteArrayInputStream(cifrado));
        assertEquals(chave.id(), c.idDaChave());
        assertTrue(c.abrir("outra senha qualquer").isEmpty());
        Chave aberta = c.abrir(SENHA).orElseThrow();
        assertEquals(chave, aberta);
        assertArrayEquals(dados(10), decifrar(cifrado, aberta));
    }

    @Test
    void mesmaSenhaGeraChavesDiferentes() {
        Chave outra = Chave.nova(SENHA, LEVE, aleatorio);
        assertTrue(!outra.id().equals(chave.id()) && !Arrays.equals(outra.mestra(), chave.mestra()));
    }

    @Test
    void adulteracoesSaoDetectadas() throws IOException {
        byte[] claro = dados(2 * S + 100);
        byte[] cifrado = cifrar(claro);

        byte[] bit = cifrado.clone();
        bit[CAB + S + 10] ^= 1;
        assertThrows(BackupInvalido.class, () -> decifrar(bit, chave), "bit trocado");

        byte[] cab = cifrado.clone();
        cab[CAB - 5] ^= 1; // tamanho do segmento: autenticado como AAD
        assertThrows(BackupInvalido.class, () -> decifrar(cab, chave), "cabeçalho alterado");

        byte[] semUltimo = Arrays.copyOf(cifrado, CAB + 2 * SEG_CIFRADO);
        assertThrows(BackupInvalido.class, () -> decifrar(semUltimo, chave), "truncado na divisa de segmentos");

        byte[] cortado = Arrays.copyOf(cifrado, cifrado.length - 1);
        assertThrows(BackupInvalido.class, () -> decifrar(cortado, chave), "truncado no meio");

        byte[] trocados = cifrado.clone();
        System.arraycopy(cifrado, CAB, trocados, CAB + SEG_CIFRADO, SEG_CIFRADO);
        System.arraycopy(cifrado, CAB + SEG_CIFRADO, trocados, CAB, SEG_CIFRADO);
        assertThrows(BackupInvalido.class, () -> decifrar(trocados, chave), "segmentos trocados de lugar");

        byte[] sobra = Arrays.copyOf(cifrado, cifrado.length + 20);
        assertThrows(BackupInvalido.class, () -> decifrar(sobra, chave), "bytes acrescentados");

        assertThrows(BackupInvalido.class, () -> decifrar(Arrays.copyOf(cifrado, 40), chave), "só parte do cabeçalho");
    }

    @Test
    void outroArquivoNaoEReconhecidoComoCifrado() {
        assertThrows(BackupInvalido.class,
                () -> CifraDeBackup.lerCabecalho(new ByteArrayInputStream("PK\u0003\u0004 zip comum".getBytes())));
    }

    @Test
    void arquivoDeChavesGuardaAAtualEAsAnteriores(@TempDir Path dados) {
        ChavesDeBackup chaves = new ChavesDeBackup(dados);
        assertTrue(chaves.atual().isEmpty());
        Instant t1 = Instant.parse("2026-12-18T12:00:00Z");
        chaves.definir(chave, t1);
        Chave nova = Chave.nova("segunda frase longa", LEVE, aleatorio);
        chaves.definir(nova, t1.plusSeconds(60));

        ChavesDeBackup relida = new ChavesDeBackup(dados);
        assertEquals(nova, relida.atual().orElseThrow().chave());
        assertEquals(t1.plusSeconds(60), relida.atual().orElseThrow().definidaEm());
        assertEquals(chave, relida.porId(chave.id()).orElseThrow(), "a anterior continua guardada");
    }
}
