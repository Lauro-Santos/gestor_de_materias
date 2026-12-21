package gestormaterias.dominio.acervo;

import gestormaterias.dominio.Textos;
import java.util.Optional;

/**
 * Tipo normativo de uma lei do acervo (§9). REFERÊNCIA: as espécies normativas usuais de um
 * município; a lista pode crescer quando a Câmara precisar.
 */
public enum TipoNormativo {
    LEI_ORGANICA("Lei Orgânica", "LOM"),
    EMENDA_A_LEI_ORGANICA("Emenda à Lei Orgânica", "ELOM"),
    LEI_COMPLEMENTAR("Lei Complementar", "LC"),
    LEI_ORDINARIA("Lei Ordinária", "LO"),
    DECRETO_LEGISLATIVO("Decreto Legislativo", "DL"),
    RESOLUCAO("Resolução", "RES"),
    DECRETO("Decreto", "DEC");

    private final String nome;
    private final String sigla;

    TipoNormativo(String nome, String sigla) {
        this.nome = nome;
        this.sigla = sigla;
    }

    public String nome() {
        return nome;
    }

    public String sigla() {
        return sigla;
    }

    /**
     * Reconhece o tipo pelo nome, pela sigla ou pelo nome da constante, sem diferenciar acentos e
     * maiúsculas. "Lei" e "Lei Municipal" valem Lei Ordinária.
     */
    public static Optional<TipoNormativo> reconhecer(String texto) {
        String k = Textos.chave(texto);
        if (k == null || k.isEmpty()) {
            return Optional.empty();
        }
        if (k.equals("lei") || k.equals("lei municipal") || k.equals("lei ordinaria municipal")) {
            return Optional.of(LEI_ORDINARIA);
        }
        for (TipoNormativo t : values()) {
            if (k.equals(Textos.chave(t.nome)) || k.equals(Textos.chave(t.sigla))
                    || k.equals(t.name().toLowerCase(java.util.Locale.ROOT))) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }
}
