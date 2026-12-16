package gestormaterias.dominio.externa;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Última situação conhecida da cópia externa de uma matéria. */
public record SituacaoDaCopia(String materiaId, EstadoDaCopia estado, String detalhe, Instant atualizadaEm) {
    public SituacaoDaCopia {
        Objects.requireNonNull(materiaId, "materiaId");
        Objects.requireNonNull(estado, "estado");
        Objects.requireNonNull(atualizadaEm, "atualizadaEm");
        detalhe = detalhe == null || detalhe.isBlank() ? null : detalhe;
    }

    public Optional<String> detalheOpcional() {
        return Optional.ofNullable(detalhe);
    }
}
