package gestormaterias.dominio.identidade;

import gestormaterias.dominio.ErroDeDominio;

/** Senha não confere, ao entrar ou ao confirmar uma operação sensível. */
public final class SenhaIncorreta extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public SenhaIncorreta(String mensagem) {
        super(mensagem);
    }
}
