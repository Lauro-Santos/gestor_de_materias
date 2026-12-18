package gestormaterias.dominio.backup;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma leitura completa de um arquivo de backup, com o resultado (§10, tabela
 * {@code verificacoes_de_backup}).
 *
 * @param problema descrição do problema; nulo quando íntegro
 * @param solicitadoPor login de quem pediu; nulo para a verificação periódica
 */
public record VerificacaoDeBackup(String backupId, String arquivo, Instant verificadoEm, boolean integro,
        String problema, String solicitadoPor) {

    public VerificacaoDeBackup {
        Objects.requireNonNull(backupId, "backupId");
        Objects.requireNonNull(arquivo, "arquivo");
        Objects.requireNonNull(verificadoEm, "verificadoEm");
        if (!integro && (problema == null || problema.isBlank())) {
            throw new IllegalArgumentException("verificação com falha sem problema descrito");
        }
    }
}
