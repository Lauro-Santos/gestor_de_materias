package gestormaterias.dominio.identidade;

/**
 * Operações configuráveis por usuário (§7, RF086). Só se aplicam ao papel operador: os demais
 * papéis têm todas.
 */
public enum Permissao {
    PROTOCOLAR("protocolar matérias"),
    CONSULTAR("consultar matérias e numeração"),
    CORRIGIR("corrigir matérias"),
    CANCELAR("cancelar matérias"),
    REUTILIZAR_NUMEROS("escolher números manualmente (reutilização)"),
    GERIR_CADASTROS("cadastrar e alterar tipos de matéria e autores"),
    /** Verificar e restaurar a pasta externa; os relatórios entram depois. */
    EXPORTAR("verificar e restaurar a pasta externa (e, no futuro, exportar relatórios)"),
    /** Ainda sem operação correspondente: entra com o módulo de selos. */
    CONFIGURAR_SELOS("configurar selos");

    private final String descricao;

    Permissao(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
