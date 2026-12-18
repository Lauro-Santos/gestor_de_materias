package gestormaterias.dominio.pesquisa;

/** Ordenação do resultado. Empates são desfeitos pelo exercício e pelo protocolo geral. */
public enum OrdemDaPesquisa {
    RECENTES_PRIMEIRO("protocolo geral, do mais recente ao mais antigo"),
    PROTOCOLO_GERAL("protocolo geral, do mais antigo ao mais recente"),
    DATA_OFICIAL("data e hora oficial"),
    IDENTIFICACAO("tipo e número da matéria"),
    /** Só com palavras: as que mais combinam com a busca primeiro. */
    RELEVANCIA("relevância das palavras");

    private final String descricao;

    OrdemDaPesquisa(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
