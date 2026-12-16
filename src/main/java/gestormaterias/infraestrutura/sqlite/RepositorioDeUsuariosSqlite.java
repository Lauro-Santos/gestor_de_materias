package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeUsuarios;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

final class RepositorioDeUsuariosSqlite implements RepositorioDeUsuarios {
    private static final String COLUNAS =
            "id, login, nome, papel, permissoes, ativo, senha, trocar_senha, tentativas_erradas, bloqueado_ate,"
            + " criado_em, alterado_em";

    private final Connection c;

    RepositorioDeUsuariosSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Usuario> buscar(String id) {
        return um("SELECT " + COLUNAS + " FROM usuarios WHERE id = ?", id);
    }

    @Override
    public Optional<Usuario> porLogin(String login) {
        return um("SELECT " + COLUNAS + " FROM usuarios WHERE login_chave = ?", Textos.chave(login));
    }

    @Override
    public List<Usuario> listar() {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS + " FROM usuarios ORDER BY nome, login");
                ResultSet rs = ps.executeQuery()) {
            List<Usuario> lista = new ArrayList<>();
            while (rs.next()) {
                lista.add(ler(rs));
            }
            return lista;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao listar usuários", e);
        }
    }

    @Override
    public boolean existeAlgum() {
        return contar("SELECT COUNT(*) FROM usuarios") > 0;
    }

    @Override
    public int administradoresAtivos() {
        return contar("SELECT COUNT(*) FROM usuarios WHERE papel = 'ADMINISTRADOR' AND ativo = 1");
    }

    @Override
    public void salvar(Usuario u) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO usuarios (id, login, login_chave, nome, papel, permissoes, ativo, senha, trocar_senha,
                                      criado_em, alterado_em, tentativas_erradas, bloqueado_ate)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    nome = excluded.nome, papel = excluded.papel, permissoes = excluded.permissoes,
                    ativo = excluded.ativo, senha = excluded.senha, trocar_senha = excluded.trocar_senha,
                    alterado_em = excluded.alterado_em, tentativas_erradas = excluded.tentativas_erradas,
                    bloqueado_ate = excluded.bloqueado_ate
                """)) {
            ps.setString(1, u.id());
            ps.setString(2, u.login());
            ps.setString(3, Textos.chave(u.login()));
            ps.setString(4, u.nome());
            ps.setString(5, u.papel().name());
            ps.setString(6, u.permissoes().stream().map(Permissao::name).sorted().collect(Collectors.joining(",")));
            ps.setInt(7, u.ativo() ? 1 : 0);
            ps.setString(8, u.senhaCodificada());
            ps.setInt(9, u.trocarSenha() ? 1 : 0);
            Jdbc.instante(ps, 10, u.criadoEm());
            Jdbc.instante(ps, 11, u.alteradoEm());
            ps.setInt(12, u.tentativasErradas());
            Jdbc.instante(ps, 13, u.bloqueadoAte().orElse(null));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar o usuário: " + e.getMessage(), e);
        }
    }

    private int contar(String sql) {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar usuários", e);
        }
    }

    private Optional<Usuario> um(String sql, String parametro) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, parametro);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(ler(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar usuários", e);
        }
    }

    private static Usuario ler(ResultSet rs) throws SQLException {
        Set<Permissao> permissoes = EnumSet.noneOf(Permissao.class);
        String lista = rs.getString("permissoes");
        if (lista != null && !lista.isEmpty()) {
            Arrays.stream(lista.split(",")).map(Permissao::valueOf).forEach(permissoes::add);
        }
        return Usuario.reconstituir(rs.getString("id"), rs.getString("login"), rs.getString("nome"),
                Papel.valueOf(rs.getString("papel")), permissoes, rs.getInt("ativo") == 1, rs.getString("senha"),
                rs.getInt("trocar_senha") == 1, rs.getInt("tentativas_erradas"),
                Jdbc.instante(rs.getString("bloqueado_ate")), Jdbc.instante(rs.getString("criado_em")),
                Jdbc.instante(rs.getString("alterado_em")));
    }
}
