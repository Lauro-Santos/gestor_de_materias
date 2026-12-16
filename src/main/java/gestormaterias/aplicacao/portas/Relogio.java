package gestormaterias.aplicacao.portas;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Fonte da data/hora real (UTC). Permite testes determinísticos. */
@FunctionalInterface
public interface Relogio {
    Instant agora();

    /** Relógio do sistema, com precisão de microssegundos (a mesma gravada no banco). */
    static Relogio sistema() {
        return () -> Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
