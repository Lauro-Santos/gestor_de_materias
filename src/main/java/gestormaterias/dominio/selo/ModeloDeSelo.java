package gestormaterias.dominio.selo;

/**
 * Modelos aprovados (§4). Logo SVG (só nos dois primeiros) ainda não implementado; o Compacto em
 * linha é exclusivamente textual.
 */
public enum ModeloDeSelo {
    INSTITUCIONAL("Institucional"),
    MINIMALISTA("Minimalista"),
    COMPACTO_EM_LINHA("Compacto em linha");

    private final String descricao;

    ModeloDeSelo(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }

    /** REFERÊNCIA: 75 × 15 mm (§4); o compacto, de uma linha só, 75 × 7 mm. */
    public double larguraMm() {
        return 75;
    }

    public double alturaMm() {
        return this == COMPACTO_EM_LINHA ? 7 : 15;
    }
}
