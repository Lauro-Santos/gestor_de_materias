package gestormaterias.dominio.backup;

import gestormaterias.dominio.ErroDeDominio;

/** Arquivo de backup ilegível, incompleto, alterado ou incompatível com esta versão do aplicativo. */
public final class BackupInvalido extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public BackupInvalido(String mensagem) {
        super(mensagem);
    }
}
