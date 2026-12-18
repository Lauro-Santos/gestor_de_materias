package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.backup.RegistroDeBackup;
import java.util.List;
import java.util.Optional;

/** Histórico das execuções de backup. Só cresce. */
public interface RepositorioDeBackups {
    /** @param usuarioId quem pediu; nulo para o automático */
    void registrar(RegistroDeBackup registro, String usuarioId);

    /** As execuções mais recentes primeiro. */
    List<RegistroDeBackup> recentes(int limite);

    Optional<RegistroDeBackup> ultimoConcluido();
}
