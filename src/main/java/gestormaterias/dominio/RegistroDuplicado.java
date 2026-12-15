package gestormaterias.dominio;

/** Já existe registro com o mesmo nome ou sigla. */
public final class RegistroDuplicado extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public RegistroDuplicado(String mensagem) {
        super(mensagem);
    }
}
