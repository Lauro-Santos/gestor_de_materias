package gestormaterias.infraestrutura.sqlite;

/** Falha de acesso ao banco, incluindo violação de restrições de integridade. */
public final class ErroDePersistencia extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ErroDePersistencia(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
