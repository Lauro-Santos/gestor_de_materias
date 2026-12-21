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

    /** Se a consulta (com um parâmetro, repetível como {@code ?1}) devolve alguma linha. */
    static boolean existe(java.sql.Connection c, String sql, String parametro) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, parametro);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha na consulta", e);
        }
    }

    /** Exclui exatamente uma linha pelo id. */
    static void excluir(java.sql.Connection c, String sql, String id) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            if (ps.executeUpdate() != 1) {
                throw new ErroDePersistencia("registro não encontrado: " + id, null);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao excluir", e);
        }
    }

    static Instant instante(String s) {
        return s == null ? null : Instant.parse(s);
    }
}
