package gestormaterias.dominio;

/** O registro procurado não existe. */
public final class RegistroInexistente extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public RegistroInexistente(String mensagem) {
        super(mensagem);
    }
}
