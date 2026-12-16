package gestormaterias.dominio;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Fuso horário institucional da Câmara (§2).
 *
 * <p>O exercício de um protocolo é o ano civil da data real no fuso institucional, nunca um ano
 * informado por quem chama: assim não é possível criar protocolos retroativos nem antecipados.
 *
 * <p>REFERÊNCIA: o padrão é {@code America/Fortaleza} (horário de Brasília, sem horário de verão,
 * fuso oficial do Rio Grande do Norte). Deve virar configuração institucional.
 */
public record CalendarioInstitucional(ZoneId fuso) {
    public static final ZoneId FUSO_PADRAO = ZoneId.of("America/Fortaleza");

    public CalendarioInstitucional {
        Objects.requireNonNull(fuso, "fuso");
    }

    public static CalendarioInstitucional padrao() {
        return new CalendarioInstitucional(FUSO_PADRAO);
    }

    /** Exercício (ano civil) do instante, no fuso institucional. */
    public int exercicioDe(Instant instante) {
        return instante.atZone(fuso).getYear();
    }

    /** Data e hora locais do instante, no fuso institucional. */
    public LocalDateTime local(Instant instante) {
        return LocalDateTime.ofInstant(instante, fuso);
    }
}
