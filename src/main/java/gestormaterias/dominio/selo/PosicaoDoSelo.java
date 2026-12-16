package gestormaterias.dominio.selo;

import gestormaterias.dominio.ErroDeDominio;
import java.util.List;

/**
 * Onde e como o selo fica numa página (§4): célula de uma grade 3 × 3 sobre a área visível da
 * página, rotação em múltiplos de 90° e escala proporcional.
 *
 * <p>Células, como a página aparece na tela: 1 2 3 no topo, 4 5 6 no meio, 7 8 9 na base. O
 * selo encosta na borda correspondente, respeitando a margem; na coluna e linha do meio, fica
 * centralizado. Grade, margem e limites de escala são REFERÊNCIA.
 *
 * @param rotacao 0, 90, 180 ou 270 graus, no sentido anti-horário (90 = selo de pé, lendo de baixo para cima)
 * @param escala em porcentagem, de 50 a 200
 */
public record PosicaoDoSelo(int celula, int rotacao, int escala) {
    public static final int ESCALA_MINIMA = 50;
    public static final int ESCALA_MAXIMA = 200;
    public static final double MARGEM_MM = 10;
    /** REFERÊNCIA: topo à direita, deitado, tamanho natural. */
    public static final PosicaoDoSelo PADRAO = new PosicaoDoSelo(3, 0, 100);

    private static final List<String> NOMES = List.of("topo, esquerda", "topo, centro", "topo, direita",
            "meio, esquerda", "centro", "meio, direita", "base, esquerda", "base, centro", "base, direita");

    public PosicaoDoSelo {
        if (celula < 1 || celula > 9) {
            throw new ErroDeDominio("a célula da grade vai de 1 a 9");
        }
        if (rotacao % 90 != 0 || rotacao < 0 || rotacao > 270) {
            throw new ErroDeDominio("a rotação do selo deve ser 0, 90, 180 ou 270 graus");
        }
        if (escala < ESCALA_MINIMA || escala > ESCALA_MAXIMA) {
            throw new ErroDeDominio("a escala do selo vai de " + ESCALA_MINIMA + "% a " + ESCALA_MAXIMA + "%");
        }
    }

    /** 0 = esquerda, 1 = centro, 2 = direita. */
    public int coluna() {
        return (celula - 1) % 3;
    }

    /** 0 = topo, 1 = meio, 2 = base. */
    public int linha() {
        return (celula - 1) / 3;
    }

    public boolean emPe() {
        return rotacao == 90 || rotacao == 270;
    }

    /** Ex.: "célula 3 (topo, direita), 0°, 100%". */
    public String descricao() {
        return "célula " + celula + " (" + NOMES.get(celula - 1) + "), " + rotacao + "°, " + escala + "%";
    }

    /** Forma compacta "3:0:100", usada para guardar e digitar. */
    public String codigo() {
        return celula + ":" + rotacao + ":" + escala;
    }

    /** Lê "célula[:rotação[:escala]]"; o que faltar vem do padrão. */
    public static PosicaoDoSelo ler(String texto) {
        String[] p = texto.strip().split("\\s*:\\s*");
        if (p.length < 1 || p.length > 3 || p[0].isEmpty()) {
            throw new ErroDeDominio("posição do selo inválida: \"" + texto + "\" (use célula:rotação:escala)");
        }
        try {
            int celula = Integer.parseInt(p[0]);
            int rotacao = p.length > 1 ? Integer.parseInt(p[1]) : PADRAO.rotacao();
            int escala = p.length > 2 ? Integer.parseInt(p[2].replace("%", "")) : PADRAO.escala();
            return new PosicaoDoSelo(celula, rotacao, escala);
        } catch (NumberFormatException e) {
            throw new ErroDeDominio("posição do selo inválida: \"" + texto + "\" (use números, ex.: 3:0:100)");
        }
    }
}
