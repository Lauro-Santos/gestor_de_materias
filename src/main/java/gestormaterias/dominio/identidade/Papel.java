package gestormaterias.dominio.identidade;

/**
 * Papel do usuário (§7). Hierarquia de referência: suporte &gt; administrador &gt; operador.
 *
 * <p>Suporte e administrador têm todas as permissões operacionais; o operador só tem as que o
 * administrador conceder. Gerenciar usuários é reservado a administrador e suporte, e a conta de
 * suporte só pode ser alterada pelo próprio suporte.
 */
public enum Papel {
    SUPORTE("suporte"),
    ADMINISTRADOR("administrador"),
    OPERADOR("operador");

    private final String descricao;

    Papel(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }

    /** Administrador e suporte gerenciam usuários e têm todas as permissões operacionais. */
    public boolean gestor() {
        return this != OPERADOR;
    }
}
