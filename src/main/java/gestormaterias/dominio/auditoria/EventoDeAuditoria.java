package gestormaterias.dominio.auditoria;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Registro imutável de auditoria (§7): quem, o quê, sobre qual registro, valores anteriores e
 * novos, motivo e data real (que não é editável).
 *
 * <p>{@code usuarioId} é nulo para ações do próprio sistema (configuração inicial, recuperação)
 * e para tentativas de entrada com login inexistente. O login é guardado como era na época.
 */
public record EventoDeAuditoria(
        String id,
        Instant ocorridoEm,
        String usuarioId,
        String usuarioLogin,
        AcaoAuditada acao,
        ObjetoAuditado objeto,
        String objetoId,
        Map<String, String> antes,
        Map<String, String> depois,
        String motivo) {

    public EventoDeAuditoria {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(ocorridoEm, "ocorridoEm");
        Objects.requireNonNull(acao, "acao");
        Objects.requireNonNull(objeto, "objeto");
        antes = congelar(antes);
        depois = congelar(depois);
    }

    public Optional<String> usuario() {
        return Optional.ofNullable(usuarioLogin);
    }

    public Optional<String> motivoInformado() {
        return Optional.ofNullable(motivo);
    }

    /** Preserva a ordem dos campos, que é a ordem em que serão exibidos. */
    private static Map<String, String> congelar(Map<String, String> m) {
        return m == null || m.isEmpty() ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(m));
    }
}
