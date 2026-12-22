package gestormaterias.dominio.selo;

import gestormaterias.dominio.ErroDeDominio;
import java.util.List;

/**
 * Onde e como o selo fica numa página (§4): posição na área visível da página, rotação em
 * múltiplos de 90° e escala proporcional.
 *
 * <p>Há duas formas de dizer a posição:
 * <ul>
 *   <li><b>Célula</b> de uma grade 3 × 3 (atalho): 1 2 3 no topo, 4 5 6 no meio, 7 8 9 na base, como a
 *       página aparece na tela. O selo encosta na borda correspondente, respeitando a margem; na coluna e
 *       linha do meio, fica centralizado. Serve a qualquer tamanho de página.</li>
 *   <li><b>Livre</b> (célula 0): o canto superior esquerdo do retângulo do selo, já girado, fica a
 *       {@code esquerdaDecimos} décimos de milímetro da borda esquerda e {@code topoDecimos} do topo da página
 *       como ela aparece na tela. É o que resulta de arrastar o selo com o mouse. O selo precisa caber
 *       inteiro na página; se não couber, a geração recusa com a página indicada, sem mover o selo sozinha.</li>
 * </ul>
 * Grade, margem, limites de escala e resolução de 0,1 mm são REFERÊNCIA.
 *
 * @param rotacao 0, 90, 180 ou 270 graus, no sentido anti-horário (90 = selo de pé, lendo de baixo para cima)
 * @param escala em porcentagem, de 50 a 200
 */
public record PosicaoDoSelo(int celula, int rotacao, int escala, int esquerdaDecimos, int topoDecimos) {
    public static final int ESCALA_MINIMA = 50;
    public static final int ESCALA_MAXIMA = 200;
    public static final double MARGEM_MM = 10;
    /** Limite de sanidade da posição livre: 2 m cobre qualquer página real. */
    public static final int DECIMOS_MAXIMOS = 20_000;
    /** REFERÊNCIA: topo à direita, deitado, tamanho natural. */
    public static final PosicaoDoSelo PADRAO = new PosicaoDoSelo(3, 0, 100);

    private static final List<String> NOMES = List.of("topo, esquerda", "topo, centro", "topo, direita",
            "meio, esquerda", "centro", "meio, direita", "base, esquerda", "base, centro", "base, direita");

    public PosicaoDoSelo {
        if (celula < 0 || celula > 9) {
            throw new ErroDeDominio("a célula da grade vai de 1 a 9 (0 = posição livre)");
        }
        if (rotacao % 90 != 0 || rotacao < 0 || rotacao > 270) {
            throw new ErroDeDominio("a rotação do selo deve ser 0, 90, 180 ou 270 graus");
        }
        if (escala < ESCALA_MINIMA || escala > ESCALA_MAXIMA) {
            throw new ErroDeDominio("a escala do selo vai de " + ESCALA_MINIMA + "% a " + ESCALA_MAXIMA + "%");
        }
        if (celula != 0 && (esquerdaDecimos != 0 || topoDecimos != 0)) {
            throw new IllegalArgumentException("posição por célula não leva coordenadas");
        }
        if (esquerdaDecimos < 0 || topoDecimos < 0 || esquerdaDecimos > DECIMOS_MAXIMOS || topoDecimos > DECIMOS_MAXIMOS) {
            throw new ErroDeDominio("a posição livre do selo vai de 0 a " + DECIMOS_MAXIMOS / 10 + " mm das bordas");
        }
    }

    /** Posição por célula da grade. */
    public PosicaoDoSelo(int celula, int rotacao, int escala) {
        this(celula, rotacao, escala, 0, 0);
        if (celula == 0) {
            throw new ErroDeDominio("a célula da grade vai de 1 a 9");
        }
    }

    /** Posição livre, em milímetros a partir da borda esquerda e do topo da página na tela. */
    public static PosicaoDoSelo livre(double esquerdaMm, double topoMm, int rotacao, int escala) {
        return new PosicaoDoSelo(0, rotacao, escala, decimos(esquerdaMm), decimos(topoMm));
    }

    private static int decimos(double mm) {
        if (Double.isNaN(mm) || Double.isInfinite(mm)) {
            throw new ErroDeDominio("posição livre do selo inválida");
        }
        long d = Math.round(mm * 10);
        if (d < 0 || d > DECIMOS_MAXIMOS) {
            throw new ErroDeDominio("a posição livre do selo vai de 0 a " + DECIMOS_MAXIMOS / 10 + " mm das bordas");
        }
        return (int) d;
    }

    public boolean livre() {
        return celula == 0;
    }

    public double esquerdaMm() {
        return esquerdaDecimos / 10.0;
    }

    public double topoMm() {
        return topoDecimos / 10.0;
    }

    /** A mesma posição com outra rotação e escala. */
    public PosicaoDoSelo com(int novaRotacao, int novaEscala) {
        return new PosicaoDoSelo(celula, novaRotacao, novaEscala, esquerdaDecimos, topoDecimos);
    }

    /** 0 = esquerda, 1 = centro, 2 = direita. Só para posição por célula. */
    public int coluna() {
        exigirCelula();
        return (celula - 1) % 3;
    }

    /** 0 = topo, 1 = meio, 2 = base. Só para posição por célula. */
    public int linha() {
        exigirCelula();
        return (celula - 1) / 3;
    }

    private void exigirCelula() {
        if (livre()) {
            throw new IllegalStateException("posição livre não tem célula");
        }
    }

    public boolean emPe() {
        return rotacao == 90 || rotacao == 270;
    }

    /** Ex.: "célula 3 (topo, direita), 0°, 100%" ou "livre, 25 mm da esquerda e 18,5 mm do topo, 0°, 100%". */
    public String descricao() {
        String onde = livre()
                ? "livre, " + mm(esquerdaDecimos) + " mm da esquerda e " + mm(topoDecimos) + " mm do topo"
                : "célula " + celula + " (" + NOMES.get(celula - 1) + ")";
        return onde + ", " + rotacao + "°, " + escala + "%";
    }

    private static String mm(int decimos) {
        return decimos % 10 == 0 ? Integer.toString(decimos / 10) : (decimos / 10) + "," + (decimos % 10);
    }

    private static String mmCodigo(int decimos) {
        return decimos % 10 == 0 ? Integer.toString(decimos / 10) : (decimos / 10) + "." + (decimos % 10);
    }

    /** Forma compacta "3:0:100" ou "L25/18.5:0:100", usada para guardar e digitar. */
    public String codigo() {
        String onde = livre() ? "L" + mmCodigo(esquerdaDecimos) + "/" + mmCodigo(topoDecimos) : Integer.toString(celula);
        return onde + ":" + rotacao + ":" + escala;
    }

    /**
     * Lê "célula[:rotação[:escala]]" ou "Lesquerda/topo[:rotação[:escala]]" (milímetros, ponto ou vírgula
     * decimal); o que faltar vem do padrão.
     */
    public static PosicaoDoSelo ler(String texto) {
        String[] p = texto.strip().split("\\s*:\\s*");
        if (p.length < 1 || p.length > 3 || p[0].isEmpty()) {
            throw new ErroDeDominio("posição do selo inválida: \"" + texto + "\" (use célula:rotação:escala ou L25/18:rotação:escala)");
        }
        try {
            int rotacao = p.length > 1 ? Integer.parseInt(p[1]) : PADRAO.rotacao();
            int escala = p.length > 2 ? Integer.parseInt(p[2].replace("%", "")) : PADRAO.escala();
            if (p[0].charAt(0) == 'L' || p[0].charAt(0) == 'l') {
                String[] xy = p[0].substring(1).strip().split("\\s*/\\s*");
                if (xy.length != 2) {
                    throw new ErroDeDominio("posição livre inválida: \"" + p[0] + "\" (use L esquerda/topo em mm, ex.: L25/18)");
                }
                return livre(Double.parseDouble(xy[0].replace(',', '.')), Double.parseDouble(xy[1].replace(',', '.')),
                        rotacao, escala);
            }
            return new PosicaoDoSelo(Integer.parseInt(p[0]), rotacao, escala);
        } catch (NumberFormatException e) {
            throw new ErroDeDominio("posição do selo inválida: \"" + texto + "\" (use números, ex.: 3:0:100 ou L25/18)");
        }
    }
}
