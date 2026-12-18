package gestormaterias.dominio.pesquisa;

/** Situação das matérias que entram numa pesquisa ou relatório. */
public enum SituacaoNaPesquisa {
    VIGENTES("protocoladas (sem as canceladas)"),
    CANCELADAS("canceladas"),
    TODAS("protocoladas e canceladas");

    private final String descricao;

    SituacaoNaPesquisa(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
