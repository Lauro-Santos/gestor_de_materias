package gestormaterias.infraestrutura.sqlite;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Pequenos auxiliares de JDBC compartilhados pelos repositórios. */
final class Jdbc {
    /**
     * Datas reais são gravadas em UTC com largura fixa ({@code 2026-12-15T13:00:00.000000Z}),
     * para que a ordem alfabética do texto seja a ordem cronológica em consultas e relatórios.
     * {@link Instant#toString()} não serve: omite as frações quando são zero.
     */
    private static final DateTimeFormatter INSTANTE =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'").withZone(ZoneOffset.UTC);

    private Jdbc() {}

    static void texto(PreparedStatement ps, int i, String valor) throws SQLException {
        if (valor == null) {
            ps.setNull(i, Types.VARCHAR);
        } else {
            ps.setString(i, valor);
        }
    }

    static void instante(PreparedStatement ps, int i, Instant valor) throws SQLException {
        texto(ps, i, formatar(valor));
    }

    static String formatar(Instant valor) {
        return valor == null ? null : INSTANTE.format(valor);
    }

    static Instant instante(String s) {
        return s == null ? null : Instant.parse(s);
    }
}
