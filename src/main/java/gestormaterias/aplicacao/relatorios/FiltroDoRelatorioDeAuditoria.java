package gestormaterias.aplicacao.relatorios;

import gestormaterias.dominio.auditoria.AcaoAuditada;
import java.util.Objects;
import java.util.Set;

/**
 * Filtros do relatório de auditoria (§7): período (data real do registro, no fuso
 * institucional), usuário e ações. Vazios não filtram.
 */
public record FiltroDoRelatorioDeAuditoria(Periodo periodo, String usuarioId, Set<AcaoAuditada> acoes) {
    public FiltroDoRelatorioDeAuditoria {
        periodo = Objects.requireNonNullElse(periodo, Periodo.todo());
        acoes = acoes == null ? Set.of() : Set.copyOf(acoes);
    }
}
