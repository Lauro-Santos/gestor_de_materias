package gestormaterias.dominio.documentos;

import gestormaterias.dominio.ErroDeDominio;

/** O arquivo não é um PDF utilizável (corrompido, protegido por senha, vazio, grande demais...). */
public final class PdfInvalido extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public PdfInvalido(String mensagem) {
        super(mensagem);
    }
}
