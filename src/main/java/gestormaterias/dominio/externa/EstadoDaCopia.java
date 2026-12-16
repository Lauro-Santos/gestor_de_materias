package gestormaterias.dominio.externa;

/** Situação da cópia externa de uma matéria (§5): separada do estado oficial da matéria. */
public enum EstadoDaCopia {
    /** Ainda não gravada (pasta não configurada ou falha a repetir). */
    PENDENTE("pendente"),
    /** A pasta externa tem exatamente os arquivos da versão vigente (ou nenhum, se cancelada). */
    EM_DIA("em dia"),
    /** Há na pasta um arquivo que o sistema não gravou, ou que foi alterado fora dele. */
    CONFLITO("conflito");

    private final String descricao;

    EstadoDaCopia(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
