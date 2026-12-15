package gestormaterias.dominio;

/** O registro está inativo e não pode ser usado em novas operações. */
public final class RegistroInativo extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public RegistroInativo(String mensagem) {
        super(mensagem);
    }
}
