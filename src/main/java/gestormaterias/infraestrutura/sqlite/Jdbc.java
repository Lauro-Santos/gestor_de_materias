package gestormaterias.infraestrutura.sqlite;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;

/** Pequenos auxiliares de JDBC compartilhados pelos repositórios. */
final class Jdbc {
    private Jdbc() {}

    static void texto(PreparedStatement ps, int i, String valor) throws SQLException {
        if (valor == null) {
            ps.setNull(i, Types.VARCHAR);
        } else {
            ps.setString(i, valor);
        }
    }

    static Instant instante(String s) {
        return s == null ? null : Instant.parse(s);
    }
}
