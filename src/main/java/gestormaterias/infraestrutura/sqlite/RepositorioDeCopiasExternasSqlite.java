package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeCopiasExternas;
import gestormaterias.dominio.externa.ArquivoExterno;
import gestormaterias.dominio.externa.EstadoDaCopia;
import gestormaterias.dominio.externa.SituacaoDaCopia;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class RepositorioDeCopiasExternasSqlite implements RepositorioDeCopiasExternas {
    private static final String SITUACAO = "SELECT materia_id, estado, detalhe, atualizada_em FROM copias_externas";
    private static final String ARQUIVO = "SELECT caminho, materia_id, sha256, gravado_em FROM arquivos_externos";

    private final Connection c;

    RepositorioDeCopiasExternasSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<SituacaoDaCopia> situacao(String materiaId) {
        List<SituacaoDaCopia> l = situacoes(SITUACAO + " WHERE materia_id = ?", materiaId);
        return l.stream().findFirst();
    }

    @Override
    public void marcar(SituacaoDaCopia s) {
        executar("""
                INSERT INTO copias_externas (materia_id, estado, detalhe, atualizada_em, marcada_em)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (materia_id) DO UPDATE SET estado = excluded.estado, detalhe = excluded.detalhe,
                    atualizada_em = excluded.atualizada_em,
                    marcada_em = CASE WHEN excluded.estado = 'PENDENTE' AND copias_externas.estado <> 'PENDENTE'
                                      THEN excluded.marcada_em ELSE copias_externas.marcada_em END
                """, s.materiaId(), s.estado().name(), s.detalhe(), Jdbc.formatar(s.atualizadaEm()),
                Jdbc.formatar(s.atualizadaEm()));
    }

    @Override
    public void marcarTodasPendentes(String detalhe, Instant em) {
        String t = Jdbc.formatar(em);
        executar("""
                INSERT INTO copias_externas (materia_id, estado, detalhe, atualizada_em, marcada_em)
                SELECT id, 'PENDENTE', ?, ?, ? FROM materias WHERE true
                ON CONFLICT (materia_id) DO UPDATE SET estado = 'PENDENTE', detalhe = excluded.detalhe,
                    atualizada_em = excluded.atualizada_em, marcada_em = excluded.marcada_em
                """, detalhe, t, t);
    }

    @Override
    public List<String> pendentes() {
        return textos("SELECT materia_id FROM copias_externas WHERE estado = 'PENDENTE' ORDER BY marcada_em, materia_id");
    }

    @Override
    public List<SituacaoDaCopia> comProblema() {
        return situacoes(SITUACAO + " WHERE estado <> 'EM_DIA' ORDER BY atualizada_em, materia_id");
    }

    @Override
    public List<String> todasAsMaterias() {
        return textos("SELECT id FROM materias ORDER BY criada_em, id");
    }

    @Override
    public List<ArquivoExterno> arquivos(String materiaId) {
        return arquivosDe(ARQUIVO + " WHERE materia_id = ? ORDER BY caminho", materiaId);
    }

    @Override
    public Optional<ArquivoExterno> arquivo(String caminho) {
        return arquivosDe(ARQUIVO + " WHERE caminho = ?", caminho).stream().findFirst();
    }

    @Override
    public void registrar(ArquivoExterno a) {
        executar("""
                INSERT INTO arquivos_externos (caminho, materia_id, sha256, gravado_em) VALUES (?, ?, ?, ?)
                ON CONFLICT (caminho) DO UPDATE SET caminho = excluded.caminho, materia_id = excluded.materia_id,
                    sha256 = excluded.sha256, gravado_em = excluded.gravado_em
                """, a.caminho(), a.materiaId(), a.sha256(), Jdbc.formatar(a.gravadoEm()));
    }

    @Override
    public void esquecer(String caminho) {
        executar("DELETE FROM arquivos_externos WHERE caminho = ?", caminho);
    }

    @Override
    public void esquecerTodos() {
        executar("DELETE FROM arquivos_externos");
    }

    // ------------------------------------------------------------------

    private void executar(String sql, String... parametros) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                Jdbc.texto(ps, i + 1, parametros[i]);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar a situação da cópia externa: " + e.getMessage(), e);
        }
    }

    private List<String> textos(String sql) {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<String> l = new ArrayList<>();
            while (rs.next()) {
                l.add(rs.getString(1));
            }
            return l;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler as cópias externas", e);
        }
    }

    private List<SituacaoDaCopia> situacoes(String sql, String... parametros) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setString(i + 1, parametros[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<SituacaoDaCopia> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(new SituacaoDaCopia(rs.getString(1), EstadoDaCopia.valueOf(rs.getString(2)),
                            rs.getString(3), Jdbc.instante(rs.getString(4))));
                }
                return l;
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler as cópias externas", e);
        }
    }

    private List<ArquivoExterno> arquivosDe(String sql, String parametro) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, parametro);
            try (ResultSet rs = ps.executeQuery()) {
                List<ArquivoExterno> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(new ArquivoExterno(rs.getString(1), rs.getString(2), rs.getString(3),
                            Jdbc.instante(rs.getString(4))));
                }
                return l;
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler os arquivos externos", e);
        }
    }
}
