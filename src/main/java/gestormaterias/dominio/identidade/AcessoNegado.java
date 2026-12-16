package gestormaterias.dominio.identidade;

import gestormaterias.dominio.ErroDeDominio;

/** O usuário não pode realizar a operação (sem permissão, conta inativa ou conta protegida). */
public final class AcessoNegado extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public AcessoNegado(String mensagem) {
        super(mensagem);
    }
}
