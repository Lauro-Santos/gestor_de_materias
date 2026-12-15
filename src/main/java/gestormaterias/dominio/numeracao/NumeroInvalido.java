package gestormaterias.dominio.numeracao;

import gestormaterias.dominio.ErroDeDominio;

/** Número fora do intervalo permitido. */
public final class NumeroInvalido extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public NumeroInvalido(String mensagem) {
        super(mensagem);
    }
}
