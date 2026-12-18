package gestormaterias.infraestrutura.seguranca;

import gestormaterias.aplicacao.portas.CodificadorDeSenhas;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

/**
 * Senhas com Argon2id (§7), implementação do Bouncy Castle, no formato PHC usado por outras
 * bibliotecas: {@code $argon2id$v=19$m=65536,t=3,p=1$<sal>$<resultado>} (Base64 sem preenchimento).
 *
 * <p>Os parâmetros ficam gravados junto com cada senha, então podem ser aumentados no futuro sem
 * invalidar as senhas existentes. A senha é normalizada em NFC antes de codificar, para que
 * "ç" digitado como um caractere ou como "c" + cedilha combinante dê o mesmo resultado.
 */
public final class Argon2idSenhas implements CodificadorDeSenhas {

    /** @param memoriaKiB memória em KiB; @param iteracoes passagens; @param paralelismo faixas */
    public record Parametros(int memoriaKiB, int iteracoes, int paralelismo) {
        public Parametros {
            if (paralelismo < 1 || paralelismo > 16 || iteracoes < 1 || iteracoes > 20
                    || memoriaKiB < 8 * paralelismo || memoriaKiB > 1 << 21) {
                throw new IllegalArgumentException("parâmetros de Argon2id fora dos limites");
            }
        }
    }

    /**
     * REFERÊNCIA: 64 MiB, 3 passagens, 1 faixa — acima do mínimo recomendado pela OWASP (19 MiB,
     * 2 passagens). Tempo por verificação a medir na máquina de referência (§13).
     */
    public static final Parametros PADRAO = new Parametros(65_536, 3, 1);

    private static final int BYTES_SAL = 16;
    private static final int BYTES_RESULTADO = 32;
    private static final Pattern FORMATO = Pattern.compile(
            "\\$argon2id\\$v=19\\$m=(\\d{1,7}),t=(\\d{1,2}),p=(\\d{1,2})\\$([A-Za-z0-9+/]{16,})\\$([A-Za-z0-9+/]{16,})");
    private static final Base64.Encoder B64 = Base64.getEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getDecoder();

    private final Parametros parametros;
    private final SecureRandom aleatorio = new SecureRandom();

    public Argon2idSenhas() {
        this(PADRAO);
    }

    public Argon2idSenhas(Parametros parametros) {
        this.parametros = Objects.requireNonNull(parametros);
    }

    @Override
    public String codificar(String senha) {
        Objects.requireNonNull(senha, "senha");
        byte[] sal = new byte[BYTES_SAL];
        aleatorio.nextBytes(sal);
        byte[] resultado = calcular(senha, sal, parametros, BYTES_RESULTADO);
        return "$argon2id$v=19$m=" + parametros.memoriaKiB() + ",t=" + parametros.iteracoes()
                + ",p=" + parametros.paralelismo() + "$" + B64.encodeToString(sal) + "$" + B64.encodeToString(resultado);
    }

    @Override
    public boolean confere(String senha, String codificada) {
        if (senha == null || codificada == null) {
            return false;
        }
        Matcher m = FORMATO.matcher(codificada);
        if (!m.matches()) {
            return false;
        }
        try {
            Parametros p = new Parametros(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3)));
            byte[] sal = B64D.decode(m.group(4));
            byte[] esperado = B64D.decode(m.group(5));
            byte[] calculado = calcular(senha, sal, p, esperado.length);
            return MessageDigest.isEqual(esperado, calculado);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Argon2id da senha normalizada em NFC: usado também para derivar a chave da criptografia
     * dos backups a partir da senha do backup.
     */
    public static byte[] calcular(String senha, byte[] sal, Parametros p, int tamanho) {
        Argon2Parameters config = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(p.memoriaKiB())
                .withIterations(p.iteracoes())
                .withParallelism(p.paralelismo())
                .withSalt(sal)
                .build();
        Argon2BytesGenerator gerador = new Argon2BytesGenerator();
        gerador.init(config);
        byte[] bytes = Normalizer.normalize(senha, Normalizer.Form.NFC).getBytes(StandardCharsets.UTF_8);
        byte[] saida = new byte[tamanho];
        try {
            gerador.generateBytes(bytes, saida);
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
        return saida;
    }
}
