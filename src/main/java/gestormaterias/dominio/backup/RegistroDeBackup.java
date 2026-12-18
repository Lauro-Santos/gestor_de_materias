package gestormaterias.dominio.backup;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma execução de backup, concluída ou com falha, no histórico do banco (§10, tabela
 * {@code backups}). Base das notificações de backup atrasado ou com falha.
 *
 * @param backupId identificador do backup gravado (nulo se falhou antes de existir)
 * @param solicitadoPor login de quem pediu; nulo para o backup automático
 */
public record RegistroDeBackup(
        String backupId,
        TipoDeBackup tipo,
        String baseId,
        String destino,
        String arquivo,
        Instant iniciadoEm,
        Instant concluidoEm,
        boolean concluido,
        long tamanho,
        int documentos,
        String mensagem,
        String solicitadoPor) {

    public RegistroDeBackup {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(destino, "destino");
        Objects.requireNonNull(iniciadoEm, "iniciadoEm");
        Objects.requireNonNull(concluidoEm, "concluidoEm");
        if (concluido && (backupId == null || arquivo == null)) {
            throw new IllegalArgumentException("backup concluído sem identificação");
        }
        if (!concluido && (mensagem == null || mensagem.isBlank())) {
            throw new IllegalArgumentException("falha sem mensagem");
        }
    }

    public Optional<String> solicitante() {
        return Optional.ofNullable(solicitadoPor);
    }
}
