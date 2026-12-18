package gestormaterias.aplicacao.relatorios;

import gestormaterias.dominio.ErroDeDominio;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Período de um relatório, em dias do fuso institucional, com os dois extremos incluídos. Nulo
 * num extremo quer dizer "sem limite".
 */
public record Periodo(LocalDate de, LocalDate ate) {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    public Periodo {
        if (de != null && ate != null && de.isAfter(ate)) {
            throw new ErroDeDominio("o período começa depois de terminar");
        }
    }

    public static Periodo todo() {
        return new Periodo(null, null);
    }

    public boolean limitado() {
        return de != null || ate != null;
    }

    /** Primeiro instante do período, ou nulo. */
    public Instant inicio(ZoneId fuso) {
        return de == null ? null : de.atStartOfDay(fuso).toInstant();
    }

    /** Primeiro instante depois do período, ou nulo. */
    public Instant fimExclusivo(ZoneId fuso) {
        return ate == null ? null : ate.plusDays(1).atStartOfDay(fuso).toInstant();
    }

    public boolean contem(Instant instante, ZoneId fuso) {
        Instant i = inicio(fuso);
        Instant f = fimExclusivo(fuso);
        return (i == null || !instante.isBefore(i)) && (f == null || instante.isBefore(f));
    }

    /** Ex.: "Período (data da correção): 01/12/2026 a 18/12/2026". */
    public String descrever(String rotulo) {
        String texto = de == null ? "até " + ate.format(DATA)
                : ate == null ? "a partir de " + de.format(DATA)
                : de.equals(ate) ? de.format(DATA)
                : de.format(DATA) + " a " + ate.format(DATA);
        return "Período (" + rotulo + "): " + texto;
    }
}
