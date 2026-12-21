package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeRecuperacao;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao.Estado;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao.Tipo;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

final class RepositorioDeRecuperacaoSqlite implements RepositorioDeRecuperacao {
    private final Connection c;

    RepositorioDeRecuperacaoSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Estado> buscar(Tipo tipo) {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT resumo, gerado_em, gerado_por, tentativas_erradas, bloqueado_ate
                FROM codigos_de_recuperacao WHERE tipo = ?""")) {
            ps.setString(1, tipo.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new Estado(tipo, rs.getString(1), Jdbc.instante(rs.getString(2)), rs.getString(3),
                        rs.getInt(4), Jdbc.instante(rs.getString(5))));
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler o código de recuperação", e);
        }
    }

    @Override
    public void salvar(Estado e) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO codigos_de_recuperacao (tipo, resumo, gerado_em, gerado_por, tentativas_erradas, bloqueado_ate)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (tipo) DO UPDATE SET resumo = excluded.resumo, gerado_em = excluded.gerado_em,
                    gerado_por = excluded.gerado_por, tentativas_erradas = excluded.tentativas_erradas,
                    bloqueado_ate = excluded.bloqueado_ate
                """)) {
            ps.setString(1, e.tipo().name());
            Jdbc.texto(ps, 2, e.resumo());
            Jdbc.instante(ps, 3, e.geradoEm());
            Jdbc.texto(ps, 4, e.geradoPor());
            ps.setInt(5, e.tentativasErradas());
            Jdbc.instante(ps, 6, e.bloqueadoAte());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new ErroDePersistencia("falha ao gravar o código de recuperação", ex);
        }
    }
}
