package gestormaterias.aplicacao.relatorios;

/** Formatos de exportação (§11, AC18). */
public enum FormatoDeRelatorio {
    PDF("pdf"),
    CSV("csv"),
    XLSX("xlsx");

    private final String extensao;

    FormatoDeRelatorio(String extensao) {
        this.extensao = extensao;
    }

    public String extensao() {
        return extensao;
    }
}
