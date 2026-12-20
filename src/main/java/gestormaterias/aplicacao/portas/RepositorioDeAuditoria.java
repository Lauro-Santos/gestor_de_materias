package gestormaterias.aplicacao.portas;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import java.util.List;

/** Registro de auditoria: só inclusão e consulta. */
public interface RepositorioDeAuditoria {
    void registrar(EventoDeAuditoria evento);

    /**
     * Maior data dos registros gravados depois da ordem dada (0 = todos), para conferir o
     * relógio. A maior data, não a do último gravado: uma entrada no sistema com o relógio
     * atrasado não pode servir de referência.
     */
    java.util.Optional<java.time.Instant> maiorData(long depoisDaOrdem);

    /** Ordem de gravação do último registro (0 se não houver). */
    long ultimaOrdem();

    /** Mais recentes primeiro. */
    List<EventoDeAuditoria> listar(FiltroDeAuditoria filtro);
}
