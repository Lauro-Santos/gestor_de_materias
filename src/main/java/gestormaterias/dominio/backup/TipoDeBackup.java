package gestormaterias.dominio.backup;

/**
 * Tipos de backup (§10). O completo traz o banco e todos os PDFs. O incremental traz o banco e
 * só os PDFs guardados depois do último completo; os demais são lidos desse completo na
 * restauração.
 */
public enum TipoDeBackup {
    COMPLETO("completo"),
    INCREMENTAL("incremental");

    private final String descricao;

    TipoDeBackup(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
