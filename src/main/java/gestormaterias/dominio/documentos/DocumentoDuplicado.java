package gestormaterias.dominio.documentos;

import gestormaterias.dominio.ErroDeDominio;

/**
 * O PDF é idêntico (mesmo SHA-256) ao de uma matéria vigente (§8). Não há como ignorar este
 * bloqueio no fluxo normal, nem pelo suporte (AC04).
 */
public final class DocumentoDuplicado extends ErroDeDominio {
    private static final long serialVersionUID = 1L;
    private final String materiaId;

    public DocumentoDuplicado(String materiaId, String identificacao, String protocoloGeral) {
        super("este PDF é idêntico ao da matéria " + identificacao + " (protocolo geral " + protocoloGeral
                + "), que está vigente");
        this.materiaId = materiaId;
    }

    public String materiaId() {
        return materiaId;
    }
}
