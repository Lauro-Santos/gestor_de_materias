package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeDocumentos;
import gestormaterias.dominio.documentos.Documento;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;

final class RepositorioDeDocumentosSqlite implements RepositorioDeDocumentos {
    private final Connection c;

    RepositorioDeDocumentosSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Documento> buscar(String hash) {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT hash, tamanho, paginas, assinaturas, docmdp, protegido, recebido_em FROM documentos WHERE hash = ?")) {
            ps.setString(1, hash);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                int p = rs.getInt(5);
                Integer docMdp = rs.wasNull() ? null : p;
                return Optional.of(new Documento(rs.getString(1), rs.getLong(2), rs.getInt(3), rs.getInt(4),
                        docMdp, rs.getInt(6) == 1, Jdbc.instante(rs.getString(7))));
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler o documento", e);
        }
    }

    @Override
    public void registrar(Documento d) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO documentos (hash, tamanho, paginas, assinaturas, docmdp, protegido, recebido_em)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (hash) DO NOTHING
                """)) {
            ps.setString(1, d.hash());
            ps.setLong(2, d.tamanho());
            ps.setInt(3, d.paginas());
            ps.setInt(4, d.assinaturas());
            if (d.docMdp() == null) {
                ps.setNull(5, Types.INTEGER);
            } else {
                ps.setInt(5, d.docMdp());
            }
            ps.setInt(6, d.protegido() ? 1 : 0);
            Jdbc.instante(ps, 7, d.recebidoEm());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao registrar o documento: " + e.getMessage(), e);
        }
    }
}
