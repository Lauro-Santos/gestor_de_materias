package gestormaterias.aplicacao.auditoria;

import gestormaterias.dominio.auditoria.ObjetoAuditado;

/**
 * Filtro de consulta à auditoria. Campos nulos não filtram.
 *
 * @param limite quantidade máxima de registros, mais recentes primeiro
 */
public record FiltroDeAuditoria(ObjetoAuditado objeto, String objetoId, String usuarioId, int limite) {
    public static final int LIMITE_PADRAO = 200;

    public FiltroDeAuditoria {
        if (limite < 1) {
            throw new IllegalArgumentException("limite deve ser positivo");
        }
    }

    public static FiltroDeAuditoria recentes(int limite) {
        return new FiltroDeAuditoria(null, null, null, limite);
    }

    public static FiltroDeAuditoria doRegistro(ObjetoAuditado objeto, String objetoId) {
        return new FiltroDeAuditoria(objeto, objetoId, null, LIMITE_PADRAO);
    }

    public static FiltroDeAuditoria doUsuario(String usuarioId) {
        return new FiltroDeAuditoria(null, null, usuarioId, LIMITE_PADRAO);
    }
}
