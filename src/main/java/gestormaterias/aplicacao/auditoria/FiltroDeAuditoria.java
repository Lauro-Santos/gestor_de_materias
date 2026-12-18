package gestormaterias.aplicacao.auditoria;

import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import java.time.Instant;
import java.util.Set;

/**
 * Filtro de consulta à auditoria. Campos nulos ou vazios não filtram.
 *
 * @param acoes ações registradas
 * @param de início do período (inclusive)
 * @param ate fim do período (exclusive)
 * @param limite quantidade máxima de registros
 * @param maisAntigosPrimeiro ordem cronológica (relatório); senão, os mais recentes primeiro
 */
public record FiltroDeAuditoria(ObjetoAuditado objeto, String objetoId, String usuarioId, Set<AcaoAuditada> acoes,
        Instant de, Instant ate, int limite, boolean maisAntigosPrimeiro) {
    public static final int LIMITE_PADRAO = 200;

    public FiltroDeAuditoria {
        if (limite < 1) {
            throw new IllegalArgumentException("limite deve ser positivo");
        }
        acoes = acoes == null ? Set.of() : Set.copyOf(acoes);
        if (de != null && ate != null && !de.isBefore(ate)) {
            throw new IllegalArgumentException("período vazio");
        }
    }

    public FiltroDeAuditoria(ObjetoAuditado objeto, String objetoId, String usuarioId, int limite) {
        this(objeto, objetoId, usuarioId, Set.of(), null, null, limite, false);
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
