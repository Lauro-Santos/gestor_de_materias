package gestormaterias.aplicacao.portas;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import java.util.List;

/** Registro de auditoria: só inclusão e consulta. */
public interface RepositorioDeAuditoria {
    void registrar(EventoDeAuditoria evento);

    /** Mais recentes primeiro. */
    List<EventoDeAuditoria> listar(FiltroDeAuditoria filtro);
}
