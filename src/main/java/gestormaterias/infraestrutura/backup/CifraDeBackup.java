package gestormaterias.infraestrutura.backup;

import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Criptografia dos arquivos de backup, só com o que vem no Java (AES-GCM e HMAC-SHA256) e o
 * Argon2id do Bouncy Castle, já usado nas senhas dos usuários.
 *
 * <p>Formato, versão 1:
 * <pre>
 * cabeçalho (89 bytes, também autenticado em cada segmento)
 *   "GMBACKUP" | versão (1 byte) | Argon2id m, t, p (3 inteiros) | sal da senha (16)
 *   | verificador da senha (32) | sal do arquivo (16) | tamanho do segmento (inteiro)
 * segmentos: AES-256-GCM do conteúdo em pedaços de até 1 MiB, cada um com etiqueta de 16 bytes
 * </pre>
 *
 * <ul>
 *   <li>Chave mestra = Argon2id(senha, sal da senha). O verificador é HMAC(chave mestra,
 *       constante): distingue senha errada de arquivo danificado sem revelar a chave.</li>
 *   <li>Chave do arquivo = HMAC(chave mestra, constante | sal do arquivo): cada arquivo tem a sua,
 *       então o contador de segmentos pode servir de nonce sem repetição.</li>
 *   <li>Nonce de cada segmento = 7 zeros | número do segmento (4 bytes) | 1 se for o último
 *       (construção STREAM): segmentos trocados de lugar, repetidos, retirados ou um arquivo
 *       truncado não passam na conferência. O último segmento sempre existe, mesmo vazio.</li>
 * </ul>
 */
final class CifraDeBackup {
    static final byte[] MAGICO = "GMBACKUP".getBytes(StandardCharsets.US_ASCII);
    static final int VERSAO = 1;
    static final int TAMANHO_DO_CABECALHO = 8 + 1 + 12 + 16 + 32 + 16 + 4;
    static final int SEGMENTO = 1024 * 1024;
    private static final int ETIQUETA = 16;
    private static final int BYTES_SAL = 16;
    private static final int BYTES_CHAVE = 32;
    private static final byte[] ROTULO_VERIFICADOR =
            "gestor-materias backup: verificador da senha".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ROTULO_ARQUIVO =
            "gestor-materias backup: chave do arquivo".getBytes(StandardCharsets.US_ASCII);

    private CifraDeBackup() {}

    /** Chave derivada de uma senha do backup. O identificador é o sal da senha em hexadecimal. */
    record Chave(Argon2idSenhas.Parametros kdf, byte[] sal, byte[] verificador, byte[] mestra) {
        Chave {
            Objects.requireNonNull(kdf, "kdf");
            sal = sal.clone();
            verificador = verificador.clone();
            mestra = mestra.clone();
            if (sal.length != BYTES_SAL || verificador.length != 32 || mestra.length != BYTES_CHAVE) {
                throw new IllegalArgumentException("chave de backup malformada");
            }
            if (!MessageDigest.isEqual(verificador, CifraDeBackup.verificador(mestra))) {
                throw new IllegalArgumentException("chave de backup não confere com o verificador");
            }
        }

        String id() {
            return HexFormat.of().formatHex(sal);
        }

        /** Nova chave a partir da senha, com sal aleatório. */
        static Chave nova(String senha, Argon2idSenhas.Parametros kdf, SecureRandom aleatorio) {
            byte[] sal = new byte[BYTES_SAL];
            aleatorio.nextBytes(sal);
            byte[] mestra = Argon2idSenhas.calcular(senha, sal, kdf, BYTES_CHAVE);
            return new Chave(kdf, sal, CifraDeBackup.verificador(mestra), mestra);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Chave c && c.kdf.equals(kdf) && Arrays.equals(c.sal, sal)
                    && Arrays.equals(c.mestra, mestra);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(sal);
        }

        @Override
        public String toString() {
            return "Chave[" + id() + "]";
        }
    }

    /** Cabeçalho lido de um arquivo cifrado. */
    record Cabecalho(byte[] bytes, Argon2idSenhas.Parametros kdf, byte[] sal, byte[] verificador, byte[] salDoArquivo,
            int segmento) {
        String idDaChave() {
            return HexFormat.of().formatHex(sal);
        }

        /** Deriva a chave a partir da senha, se ela conferir com o verificador do arquivo. */
        java.util.Optional<Chave> abrir(String senha) {
            byte[] mestra = Argon2idSenhas.calcular(senha, sal, kdf, BYTES_CHAVE);
            if (!MessageDigest.isEqual(verificador, CifraDeBackup.verificador(mestra))) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new Chave(kdf, sal, verificador, mestra));
        }
    }

    /** Indica se o início do arquivo é o de um backup cifrado. */
    static boolean cifrado(byte[] inicio) {
        return inicio.length >= MAGICO.length && Arrays.equals(Arrays.copyOf(inicio, MAGICO.length), MAGICO);
    }

    /**
     * Lê e valida o cabeçalho.
     *
     * @throws BackupInvalido se não for um backup cifrado reconhecido
     */
    static Cabecalho lerCabecalho(InputStream in) throws IOException {
        byte[] bytes = new byte[TAMANHO_DO_CABECALHO];
        int lidos = in.readNBytes(bytes, 0, bytes.length);
        if (lidos < MAGICO.length || !cifrado(bytes)) {
            throw new BackupInvalido("o arquivo não é um backup cifrado");
        }
        if (lidos < bytes.length) {
            throw new BackupInvalido("o arquivo de backup está truncado");
        }
        DataInputStream d = new DataInputStream(new ByteArrayInputStream(bytes, MAGICO.length, bytes.length));
        int versao = d.readUnsignedByte();
        if (versao != VERSAO) {
            throw new BackupInvalido("o backup foi cifrado num formato mais novo (versão " + versao
                    + "); atualize o aplicativo antes de usá-lo");
        }
        Argon2idSenhas.Parametros kdf;
        try {
            kdf = new Argon2idSenhas.Parametros(d.readInt(), d.readInt(), d.readInt());
        } catch (IllegalArgumentException e) {
            throw new BackupInvalido("cabeçalho do backup danificado (parâmetros da senha)");
        }
        byte[] sal = d.readNBytes(BYTES_SAL);
        byte[] verificador = d.readNBytes(32);
        byte[] salDoArquivo = d.readNBytes(BYTES_SAL);
        int segmento = d.readInt();
        if (segmento < 1024 || segmento > 64 * 1024 * 1024) {
            throw new BackupInvalido("cabeçalho do backup danificado (tamanho do segmento)");
        }
        return new Cabecalho(bytes, kdf, sal, verificador, salDoArquivo, segmento);
    }

    /**
     * Fluxo que cifra o que receber e grava em {@code destino}, a começar pelo cabeçalho. Fechá-lo
     * grava o último segmento e esvazia {@code destino}, mas não o fecha: quem o abriu ainda
     * precisa forçar a gravação no disco.
     */
    static OutputStream cifrar(OutputStream destino, Chave chave, SecureRandom aleatorio) throws IOException {
        byte[] salDoArquivo = new byte[BYTES_SAL];
        aleatorio.nextBytes(salDoArquivo);
        ByteArrayOutputStream b = new ByteArrayOutputStream(TAMANHO_DO_CABECALHO);
        DataOutputStream d = new DataOutputStream(b);
        d.write(MAGICO);
        d.writeByte(VERSAO);
        d.writeInt(chave.kdf().memoriaKiB());
        d.writeInt(chave.kdf().iteracoes());
        d.writeInt(chave.kdf().paralelismo());
        d.write(chave.sal());
        d.write(chave.verificador());
        d.write(salDoArquivo);
        d.writeInt(SEGMENTO);
        d.flush();
        byte[] cabecalho = b.toByteArray();
        destino.write(cabecalho);
        return new Saida(destino, chaveDoArquivo(chave, salDoArquivo), cabecalho, SEGMENTO);
    }

    /**
     * Fluxo que decifra o conteúdo que vem depois do cabeçalho já lido.
     *
     * @throws BackupInvalido na leitura, se um segmento não conferir ou o arquivo estiver truncado
     */
    static InputStream decifrar(InputStream origem, Cabecalho cabecalho, Chave chave) {
        if (!Arrays.equals(cabecalho.sal(), chave.sal())) {
            throw new IllegalArgumentException("a chave não é a deste backup");
        }
        return new Entrada(origem, chaveDoArquivo(chave, cabecalho.salDoArquivo()), cabecalho.bytes(),
                cabecalho.segmento());
    }

    // ------------------------------------------------------------------ primitivas

    static byte[] verificador(byte[] mestra) {
        return hmac(mestra, ROTULO_VERIFICADOR, new byte[0]);
    }

    private static SecretKeySpec chaveDoArquivo(Chave chave, byte[] salDoArquivo) {
        return new SecretKeySpec(hmac(chave.mestra(), ROTULO_ARQUIVO, salDoArquivo), "AES");
    }

    private static byte[] hmac(byte[] chave, byte[] rotulo, byte[] dados) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(chave, "HmacSHA256"));
            mac.update(rotulo);
            mac.update(dados);
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static GCMParameterSpec nonce(long numero, boolean ultimo) {
        if (numero > 0xFFFF_FFFFL) {
            throw new IllegalStateException("backup grande demais para o formato");
        }
        ByteBuffer n = ByteBuffer.allocate(12);
        n.position(7);
        n.putInt((int) numero);
        n.put((byte) (ultimo ? 1 : 0));
        return new GCMParameterSpec(ETIQUETA * 8, n.array());
    }

    private static Cipher cifra(int modo, SecretKeySpec chave, long numero, boolean ultimo, byte[] cabecalho) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(modo, chave, nonce(numero, ultimo));
            c.updateAAD(cabecalho);
            return c;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ fluxos

    private static final class Saida extends OutputStream {
        private final OutputStream destino;
        private final SecretKeySpec chave;
        private final byte[] cabecalho;
        private final byte[] pedaco;
        private int usado;
        private long numero;
        private boolean fechado;

        Saida(OutputStream destino, SecretKeySpec chave, byte[] cabecalho, int segmento) {
            this.destino = destino;
            this.chave = chave;
            this.cabecalho = cabecalho;
            this.pedaco = new byte[segmento];
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (fechado) {
                throw new IOException("fluxo fechado");
            }
            while (len > 0) {
                if (usado == pedaco.length) {
                    // só grava um segmento cheio quando chega mais conteúdo: o último é marcado no close
                    selar(false);
                }
                int n = Math.min(len, pedaco.length - usado);
                System.arraycopy(b, off, pedaco, usado, n);
                usado += n;
                off += n;
                len -= n;
            }
        }

        private void selar(boolean ultimo) throws IOException {
            try {
                destino.write(cifra(Cipher.ENCRYPT_MODE, chave, numero++, ultimo, cabecalho).doFinal(pedaco, 0, usado));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
            usado = 0;
        }

        /** Não repassa: o segmento só é gravado cheio ou no fechamento. */
        @Override
        public void flush() throws IOException {
            destino.flush();
        }

        @Override
        public void close() throws IOException {
            if (fechado) {
                return;
            }
            fechado = true;
            try {
                selar(true);
                destino.flush();
            } finally {
                Arrays.fill(pedaco, (byte) 0);
            }
        }
    }

    private static final class Entrada extends InputStream {
        private final InputStream origem;
        private final SecretKeySpec chave;
        private final byte[] cabecalho;
        private final byte[] cifrado;
        private byte[] claro = new byte[0];
        private int pos;
        private long numero;
        private boolean terminou;
        private int adiantado = -1; // primeiro byte do segmento seguinte, já lido

        Entrada(InputStream origem, SecretKeySpec chave, byte[] cabecalho, int segmento) {
            this.origem = origem;
            this.chave = chave;
            this.cabecalho = cabecalho;
            this.cifrado = new byte[segmento + ETIQUETA];
        }

        @Override
        public int read() throws IOException {
            byte[] um = new byte[1];
            int n = read(um, 0, 1);
            return n < 0 ? -1 : um[0] & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) {
                return 0;
            }
            while (pos == claro.length) {
                if (terminou) {
                    return -1;
                }
                proximo();
            }
            int n = Math.min(len, claro.length - pos);
            System.arraycopy(claro, pos, b, off, n);
            pos += n;
            return n;
        }

        private void proximo() throws IOException {
            int n = 0;
            if (adiantado >= 0) {
                cifrado[n++] = (byte) adiantado;
                adiantado = -1;
            }
            n += origem.readNBytes(cifrado, n, cifrado.length - n);
            boolean ultimo;
            if (n < cifrado.length) {
                ultimo = true;
            } else {
                adiantado = origem.read();
                ultimo = adiantado < 0;
            }
            if (n < ETIQUETA) {
                throw new BackupInvalido("o arquivo de backup está truncado");
            }
            try {
                claro = cifra(Cipher.DECRYPT_MODE, chave, numero++, ultimo, cabecalho).doFinal(cifrado, 0, n);
            } catch (AEADBadTagException e) {
                throw new BackupInvalido("o arquivo de backup está danificado ou truncado (segmento " + (numero - 1) + ")");
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
            pos = 0;
            terminou = ultimo;
        }

        @Override
        public void close() throws IOException {
            origem.close();
        }
    }

    /** Lê até o fim, para que a conferência do último segmento aconteça. */
    static void esgotar(InputStream in) throws IOException {
        byte[] buf = new byte[64 * 1024];
        while (in.read(buf) >= 0) {
            // descarta
        }
    }
}
