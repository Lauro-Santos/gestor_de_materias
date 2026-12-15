package gestormaterias.dominio.numeracao;

import gestormaterias.dominio.ErroDeDominio;

/** O número já está vigente ou reservado no mesmo escopo. */
public final class NumeroOcupado extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public NumeroOcupado(String mensagem) {
        super(mensagem);
    }
}
