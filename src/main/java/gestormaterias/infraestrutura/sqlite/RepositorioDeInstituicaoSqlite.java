package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeInstituicao;
import gestormaterias.dominio.instituicao.CampoDoSelo;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

final class RepositorioDeInstituicaoSqlite implements RepositorioDeInstituicao {
    private final Connection c;

    RepositorioDeInstituicaoSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<RegistroInstitucional> vigente() {
        List<RegistroInstitucional> l = consultar("SELECT * FROM dados_institucionais ORDER BY id DESC LIMIT 1", null);
        return l.stream().findFirst();
    }

    @Override
    public Optional<RegistroInstitucional> buscar(long id) {
        return consultar("SELECT * FROM dados_institucionais WHERE id = ?", id).stream().findFirst();
    }

    @Override
    public List<RegistroInstitucional> historico() {
        return consultar("SELECT * FROM dados_institucionais ORDER BY id DESC", null);
    }

    @Override
    public RegistroInstitucional registrar(DadosInstitucionais d, Instant em, String usuarioId) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO dados_institucionais
                    (nome, departamento, municipio, uf, cnpj, texto_livre, campos_selo, vigente_desde, alterado_por)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, d.nome());
            Jdbc.texto(ps, 2, d.departamento());
            Jdbc.texto(ps, 3, d.municipio());
            Jdbc.texto(ps, 4, d.uf());
            Jdbc.texto(ps, 5, d.cnpj());
            Jdbc.texto(ps, 6, d.textoLivre());
            ps.setString(7, d.noSelo().isEmpty() ? ""
                    : EnumSet.copyOf(d.noSelo()).stream().map(Enum::name).collect(Collectors.joining(",")));
            Jdbc.instante(ps, 8, em);
            Jdbc.texto(ps, 9, usuarioId);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                rs.next();
                return new RegistroInstitucional(rs.getLong(1), d, em, usuarioId);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar os dados da Câmara", e);
        }
    }

    private List<RegistroInstitucional> consultar(String sql, Long id) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            if (id != null) {
                ps.setLong(1, id);
            }
            List<RegistroInstitucional> l = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String campos = rs.getString("campos_selo");
                    Set<CampoDoSelo> noSelo = campos.isEmpty() ? Set.of()
                            : Arrays.stream(campos.split(",")).map(CampoDoSelo::valueOf).collect(Collectors.toSet());
                    DadosInstitucionais d = new DadosInstitucionais(rs.getString("nome"), rs.getString("departamento"),
                            rs.getString("municipio"), rs.getString("uf"), rs.getString("cnpj"),
                            rs.getString("texto_livre"), noSelo);
                    l.add(new RegistroInstitucional(rs.getLong("id"), d, Jdbc.instante(rs.getString("vigente_desde")),
                            rs.getString("alterado_por")));
                }
            }
            return l;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler os dados da Câmara", e);
        }
    }
}
