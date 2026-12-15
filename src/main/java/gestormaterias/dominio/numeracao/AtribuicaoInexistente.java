package gestormaterias.dominio.numeracao;

import gestormaterias.dominio.ErroDeDominio;

/** Atribuição não pertence a esta sequência. */
public final class AtribuicaoInexistente extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public AtribuicaoInexistente(String mensagem) {
        super(mensagem);
    }
}
