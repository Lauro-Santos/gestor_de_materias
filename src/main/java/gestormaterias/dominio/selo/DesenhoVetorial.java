package gestormaterias.dominio.selo;

import java.util.List;
import java.util.Objects;

/**
 * Logo convertida em formas geométricas, já com as transformações do SVG aplicadas, nas
 * coordenadas do SVG (eixo y para baixo). As cores ficam reduzidas à luminosidade (0 = preto,
 * 1 = branco), já com a opacidade: a logo é sempre desenhada numa cor só (§4, recoloração).
 *
 * @param x início da área visível (viewBox) do SVG
 * @param largura largura da área visível; com a altura, dá a proporção a preservar
 */
public record DesenhoVetorial(double x, double y, double largura, double altura, List<Forma> formas) {

    public DesenhoVetorial {
        if (!(largura > 0) || !(altura > 0)) {
            throw new IllegalArgumentException("área do desenho vazia");
        }
        formas = List.copyOf(formas);
    }

    /** Proporção largura/altura. */
    public double proporcao() {
        return largura / altura;
    }

    public int segmentos() {
        return formas.stream().mapToInt(f -> f.segmentos().size()).sum();
    }

    public enum TipoDeSegmento { MOVER, LINHA, CURVA, FECHAR }

    /** MOVER e LINHA: (x, y); CURVA: dois pontos de controle e o ponto final (6 números); FECHAR: nenhum. */
    public record Segmento(TipoDeSegmento tipo, double[] pontos) {
        public Segmento {
            Objects.requireNonNull(tipo);
            pontos = pontos.clone();
        }

        @Override
        public double[] pontos() {
            return pontos.clone();
        }
    }

    /**
     * Uma forma: o caminho, o preenchimento e o contorno (nulos quando ausentes).
     *
     * @param preenchimento luminosidade do preenchimento
     * @param parImpar regra de preenchimento "evenodd" (a padrão é "nonzero")
     * @param contorno luminosidade do contorno
     * @param larguraDoContorno nas coordenadas do SVG, já com a escala da transformação
     * @param opacidadeDoPreenchimento 0 (transparente) a 1 (opaco), já multiplicada pela dos grupos
     * @param opacidadeDoContorno idem, para o contorno
     */
    public record Forma(List<Segmento> segmentos, Double preenchimento, boolean parImpar, Double contorno,
            double larguraDoContorno, double opacidadeDoPreenchimento, double opacidadeDoContorno) {
        public Forma {
            segmentos = List.copyOf(segmentos);
            if (!(opacidadeDoPreenchimento > 0 && opacidadeDoPreenchimento <= 1)
                    || !(opacidadeDoContorno > 0 && opacidadeDoContorno <= 1)) {
                throw new IllegalArgumentException("opacidade fora de (0, 1]");
            }
        }

        /** Opaca. */
        public Forma(List<Segmento> segmentos, Double preenchimento, boolean parImpar, Double contorno,
                double larguraDoContorno) {
            this(segmentos, preenchimento, parImpar, contorno, larguraDoContorno, 1, 1);
        }
    }
}
