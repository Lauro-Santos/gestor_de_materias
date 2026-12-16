package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeConfiguracoes;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

final class RepositorioDeConfiguracoesSqlite implements RepositorioDeConfiguracoes {
    private final Connection c;

    RepositorioDeConfiguracoesSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<String> ler(String chave) {
        try (PreparedStatement ps = c.prepareStatement("SELECT valor FROM configuracoes WHERE chave = ?")) {
            ps.setString(1, chave);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler a configuração", e);
        }
    }

    @Override
    public void gravar(String chave, String valor, Instant em) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO configuracoes (chave, valor, alterada_em) VALUES (?, ?, ?)
                ON CONFLICT (chave) DO UPDATE SET valor = excluded.valor, alterada_em = excluded.alterada_em
                """)) {
            ps.setString(1, chave);
            ps.setString(2, valor);
            Jdbc.instante(ps, 3, em);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar a configuração", e);
        }
    }
}
