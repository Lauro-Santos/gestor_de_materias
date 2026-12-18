package gestormaterias.dominio.selo;

import gestormaterias.dominio.ErroDeDominio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Logo da Câmara no selo (§4, RF069–076, RN020–022): SVG vetorial, recolorido numa cor só,
 * opcional e só nos modelos Institucional e Minimalista. O SVG é lido e conferido ao ser criado
 * ({@link LeitorDeSvg}); o texto original é guardado, e o desenho, refeito dele.
 *
 * @param tamanho altura da logo em porcentagem da altura útil do selo
 */
public final class LogoDoSelo {
    /** Tamanho máximo do arquivo SVG (REFERÊNCIA). */
    public static final int MAX_BYTES = 512 * 1024;
    public static final int MIN_TAMANHO = 50;
    public static final int MAX_TAMANHO = 100;
    /** A logo não ocupa mais que esta fração da largura do selo; se for mais larga, é reduzida (REFERÊNCIA). */
    public static final double FRACAO_MAXIMA_DA_LARGURA = 0.35;

    /** APROVADO (§4): cinza claro ou a cor do selo. */
    public enum Cor {
        CINZA_CLARO("cinza claro"), COR_DO_SELO("cor do selo");

        private final String descricao;

        Cor(String d) {
            descricao = d;
        }

        public String descricao() {
            return descricao;
        }
    }

    public enum Lado {
        ESQUERDA("à esquerda do texto"), DIREITA("à direita do texto");

        private final String descricao;

        Lado(String d) {
            descricao = d;
        }

        public String descricao() {
            return descricao;
        }
    }

    private final String svg;
    private final Cor cor;
    private final Lado lado;
    private final int tamanho;
    private final DesenhoVetorial desenho;
    private final String sha256;

    public LogoDoSelo(String svg, Cor cor, Lado lado, int tamanho) {
        Objects.requireNonNull(svg, "svg");
        this.cor = Objects.requireNonNull(cor, "cor");
        this.lado = Objects.requireNonNull(lado, "lado");
        byte[] bytes = svg.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) {
            throw new ErroDeDominio("o SVG da logo passa de " + MAX_BYTES / 1024 + " KB; simplifique-o no editor");
        }
        if (tamanho < MIN_TAMANHO || tamanho > MAX_TAMANHO) {
            throw new ErroDeDominio("o tamanho da logo deve ficar entre " + MIN_TAMANHO + "% e " + MAX_TAMANHO
                    + "% da altura do selo");
        }
        this.svg = svg;
        this.tamanho = tamanho;
        this.desenho = LeitorDeSvg.ler(svg);
        try {
            this.sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String svg() {
        return svg;
    }

    public Cor cor() {
        return cor;
    }

    public Lado lado() {
        return lado;
    }

    public int tamanho() {
        return tamanho;
    }

    public DesenhoVetorial desenho() {
        return desenho;
    }

    public String sha256() {
        return sha256;
    }

    public LogoDoSelo com(Cor c, Lado l, int t) {
        return new LogoDoSelo(svg, c, l, t);
    }

    /** Para a auditoria e a tela: identifica o arquivo pelo início do SHA-256. */
    public String descricao() {
        return "SVG " + sha256.substring(0, 12) + " (" + desenho.formas().size() + " formas), " + cor.descricao() + ", "
                + lado.descricao() + ", " + tamanho + "% da altura";
    }

    /** RN020–022: só nos modelos Institucional e Minimalista; o Compacto é só texto. */
    public static boolean cabeNo(ModeloDeSelo modelo) {
        return modelo != ModeloDeSelo.COMPACTO_EM_LINHA;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LogoDoSelo l && l.svg.equals(svg) && l.cor == cor && l.lado == lado && l.tamanho == tamanho;
    }

    @Override
    public int hashCode() {
        return Objects.hash(sha256, cor, lado, tamanho);
    }

    @Override
    public String toString() {
        return "LogoDoSelo[" + descricao() + "]";
    }
}
