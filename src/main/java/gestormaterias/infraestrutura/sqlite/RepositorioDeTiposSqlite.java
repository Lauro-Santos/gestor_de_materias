package gestormaterias.infraestrutura.sqlite;

import static gestormaterias.infraestrutura.sqlite.Jdbc.texto;

import gestormaterias.aplicacao.portas.RepositorioDeTipos;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class RepositorioDeTiposSqlite implements RepositorioDeTipos {
    private static final String COLUNAS = "id, nome, sigla, descricao, ativo, criado_em, alterado_em";

    private final Connection c;

    RepositorioDeTiposSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<TipoDeMateria> buscar(String id) {
        return um("SELECT " + COLUNAS + " FROM tipos_materia WHERE id = ?", id);
    }

    @Override
    public List<TipoDeMateria> listar(boolean incluirInativos) {
        String sql = "SELECT " + COLUNAS + " FROM tipos_materia"
                + (incluirInativos ? "" : " WHERE ativo = 1") + " ORDER BY nome_chave";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<TipoDeMateria> lista = new ArrayList<>();
            while (rs.next()) {
                lista.add(ler(rs));
            }
            return lista;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao listar tipos de matéria", e);
        }
    }

    @Override
    public Optional<TipoDeMateria> conflitante(String nome, String sigla, String ignorarId) {
        String sc = Textos.chave(sigla);
        return um("SELECT " + COLUNAS + " FROM tipos_materia WHERE id <> ? AND (nome_chave = ? OR sigla_chave = ?)"
                + " ORDER BY nome_chave LIMIT 1", ignorarId == null ? "" : ignorarId, Textos.chave(nome), sc);
    }

    @Override
    public Optional<gestormaterias.dominio.selo.ConfiguracaoDoSelo> seloPadrao(String tipoId) {
        try (PreparedStatement ps = c.prepareStatement("SELECT selo_padrao FROM tipos_materia WHERE id = ?")) {
            ps.setString(1, tipoId);
            try (ResultSet rs = ps.executeQuery()) {
                String v = rs.next() ? rs.getString(1) : null;
                return Optional.ofNullable(v).map(gestormaterias.dominio.selo.ConfiguracaoDoSelo::ler);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler o selo padrão do tipo", e);
        }
    }

    @Override
    public boolean comparaComLeis(String tipoId) {
        return Jdbc.existe(c, "SELECT 1 FROM tipos_materia WHERE id = ? AND compara_com_leis = 1", tipoId);
    }

    @Override
    public void definirComparaComLeis(String tipoId, boolean compara, java.time.Instant em) {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE tipos_materia SET compara_com_leis = ?, alterado_em = ? WHERE id = ?")) {
            ps.setInt(1, compara ? 1 : 0);
            Jdbc.instante(ps, 2, em);
            ps.setString(3, tipoId);
            if (ps.executeUpdate() != 1) {
                throw new ErroDePersistencia("tipo de matéria não encontrado: " + tipoId, null);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar a comparação com as leis do tipo", e);
        }
    }

    @Override
    public void definirSeloPadrao(String tipoId, gestormaterias.dominio.selo.ConfiguracaoDoSelo selo,
            java.time.Instant em) {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE tipos_materia SET selo_padrao = ?, alterado_em = ? WHERE id = ?")) {
            ps.setString(1, selo == null ? null : selo.codigo());
            Jdbc.instante(ps, 2, em);
            ps.setString(3, tipoId);
            if (ps.executeUpdate() != 1) {
                throw new ErroDePersistencia("tipo de matéria não encontrado: " + tipoId, null);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar o selo padrão do tipo", e);
        }
    }

    @Override
    public boolean usado(String tipoId) {
        return Jdbc.existe(c, """
                SELECT 1 WHERE EXISTS (SELECT 1 FROM materia_versoes WHERE tipo_id = ?1)
                            OR EXISTS (SELECT 1 FROM rascunhos WHERE tipo_id = ?1)
                            OR EXISTS (SELECT 1 FROM sequencias WHERE tipo_id = ?1)
                """, tipoId);
    }

    @Override
    public void excluir(String tipoId) {
        Jdbc.excluir(c, "DELETE FROM tipos_materia WHERE id = ?", tipoId);
    }

    @Override
    public void salvar(TipoDeMateria t) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO tipos_materia (id, nome, nome_chave, sigla, sigla_chave, descricao, ativo, criado_em, alterado_em)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    nome = excluded.nome, nome_chave = excluded.nome_chave,
                    sigla = excluded.sigla, sigla_chave = excluded.sigla_chave,
                    descricao = excluded.descricao, ativo = excluded.ativo, alterado_em = excluded.alterado_em
                """)) {
            ps.setString(1, t.id());
            ps.setString(2, t.nome());
            ps.setString(3, Textos.chave(t.nome()));
            texto(ps, 4, t.sigla().orElse(null));
            texto(ps, 5, Textos.chave(t.sigla().orElse(null)));
            texto(ps, 6, t.descricao().orElse(null));
            ps.setInt(7, t.ativo() ? 1 : 0);
            Jdbc.instante(ps, 8, t.criadoEm());
            Jdbc.instante(ps, 9, t.alteradoEm());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar o tipo de matéria: " + e.getMessage(), e);
        }
    }

    private Optional<TipoDeMateria> um(String sql, String... parametros) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                texto(ps, i + 1, parametros[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(ler(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar tipos de matéria", e);
        }
    }

    private static TipoDeMateria ler(ResultSet rs) throws SQLException {
        return TipoDeMateria.reconstituir(
                rs.getString("id"), rs.getString("nome"), rs.getString("sigla"), rs.getString("descricao"),
                rs.getInt("ativo") == 1, Instant.parse(rs.getString("criado_em")),
                Instant.parse(rs.getString("alterado_em")));
    }
}
