package gestormaterias.aplicacao.portas;

import java.time.Instant;

/** Fonte da data/hora real (UTC). Permite testes determinísticos. */
@FunctionalInterface
public interface Relogio {
    Instant agora();

    static Relogio sistema() {
        return Instant::now;
    }
}
