package gestormaterias.dominio.identidade;

import gestormaterias.dominio.ErroDeDominio;
import java.time.Instant;
import java.util.Objects;

/** A conta está temporariamente bloqueada por excesso de senhas erradas. */
public final class ContaBloqueada extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    private final Instant ate;

    public ContaBloqueada(Instant ate) {
        super("conta bloqueada por excesso de senhas erradas; aguarde ou peça a um administrador para desbloquear");
        this.ate = Objects.requireNonNull(ate);
    }

    /** Quando o bloqueio termina sozinho. */
    public Instant ate() {
        return ate;
    }
}
