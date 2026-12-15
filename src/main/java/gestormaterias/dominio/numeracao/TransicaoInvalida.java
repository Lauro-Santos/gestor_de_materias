package gestormaterias.dominio.numeracao;

import gestormaterias.dominio.ErroDeDominio;

/** Operação incompatível com o estado atual da atribuição. */
public final class TransicaoInvalida extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public TransicaoInvalida(String mensagem) {
        super(mensagem);
    }
}
