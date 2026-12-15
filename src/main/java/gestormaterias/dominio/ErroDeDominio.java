package gestormaterias.dominio;

/** Violação de uma regra de negócio. */
public class ErroDeDominio extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ErroDeDominio(String mensagem) {
        super(mensagem);
    }
}
