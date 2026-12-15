package gestormaterias.dominio.numeracao;

import gestormaterias.dominio.ErroDeDominio;

/** Dados reconstituídos são inconsistentes. */
public final class InvarianteViolada extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public InvarianteViolada(String mensagem) {
        super(mensagem);
    }
}
