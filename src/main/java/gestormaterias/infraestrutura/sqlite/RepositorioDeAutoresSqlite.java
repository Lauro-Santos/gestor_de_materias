package gestormaterias.infraestrutura.sqlite;

import static gestormaterias.infraestrutura.sqlite.Jdbc.texto;

import gestormaterias.aplicacao.portas.RepositorioDeAutores;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class RepositorioDeAutoresSqlite implements RepositorioDeAutores {
    private static final String COLUNAS =
            "id, exercicio, nome, natureza, ativo, copiado_de, criado_em, alterado_em";

    private final Connection c;

    RepositorioDeAutoresSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Autor> buscar(String id) {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS + " FROM autores WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(ler(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar autor", e);
        }
    }

    @Override
    public List<Autor> listar(int exercicio, boolean incluirInativos) {
        String sql = "SELECT " + COLUNAS + " FROM autores WHERE exercicio = ?"
                + (incluirInativos ? "" : " AND ativo = 1") + " ORDER BY nome_chave";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, exercicio);
            try (ResultSet rs = ps.executeQuery()) {
                List<Autor> lista = new ArrayList<>();
                while (rs.next()) {
                    lista.add(ler(rs));
                }
                return lista;
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao listar autores", e);
        }
    }

    @Override
    public Optional<Autor> homonimo(int exercicio, String nome, String ignorarId) {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS
                + " FROM autores WHERE exercicio = ? AND nome_chave = ? AND id <> ? LIMIT 1")) {
            ps.setInt(1, exercicio);
            ps.setString(2, Textos.chave(nome));
            ps.setString(3, ignorarId == null ? "" : ignorarId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(ler(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar autores", e);
        }
    }

    @Override
    public boolean usado(String autorId) {
        return Jdbc.existe(c, """
                SELECT 1 WHERE EXISTS (SELECT 1 FROM versao_autores WHERE autor_id = ?1)
                            OR EXISTS (SELECT 1 FROM rascunho_autores WHERE autor_id = ?1)
                            OR EXISTS (SELECT 1 FROM autores WHERE copiado_de = ?1)
                """, autorId);
    }

    @Override
    public void excluir(String autorId) {
        Jdbc.excluir(c, "DELETE FROM autores WHERE id = ?", autorId);
    }

    @Override
    public void salvar(Autor a) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO autores (id, exercicio, nome, nome_chave, natureza, ativo, copiado_de, criado_em, alterado_em)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    nome = excluded.nome, nome_chave = excluded.nome_chave, natureza = excluded.natureza,
                    ativo = excluded.ativo, alterado_em = excluded.alterado_em
                """)) {
            ps.setString(1, a.id());
            ps.setInt(2, a.exercicio());
            ps.setString(3, a.nome());
            ps.setString(4, Textos.chave(a.nome()));
            ps.setString(5, a.natureza().name());
            ps.setInt(6, a.ativo() ? 1 : 0);
            texto(ps, 7, a.copiadoDeId().orElse(null));
            Jdbc.instante(ps, 8, a.criadoEm());
            Jdbc.instante(ps, 9, a.alteradoEm());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar o autor: " + e.getMessage(), e);
        }
    }

    private static Autor ler(ResultSet rs) throws SQLException {
        return Autor.reconstituir(
                rs.getString("id"), rs.getInt("exercicio"), rs.getString("nome"),
                NaturezaAutor.valueOf(rs.getString("natureza")), rs.getInt("ativo") == 1,
                rs.getString("copiado_de"), Instant.parse(rs.getString("criado_em")),
                Instant.parse(rs.getString("alterado_em")));
    }
}
