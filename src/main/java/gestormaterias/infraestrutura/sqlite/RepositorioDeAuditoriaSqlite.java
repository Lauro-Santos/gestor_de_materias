package gestormaterias.infraestrutura.sqlite;

import static gestormaterias.infraestrutura.sqlite.Jdbc.texto;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.portas.RepositorioDeAuditoria;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

final class RepositorioDeAuditoriaSqlite implements RepositorioDeAuditoria {
    private final Connection c;

    RepositorioDeAuditoriaSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public java.util.Optional<java.time.Instant> maiorData(long depoisDaOrdem) {
        // Datas gravadas com largura fixa (Jdbc.formatar): a ordem do texto é a ordem do tempo.
        try (PreparedStatement ps = c.prepareStatement("SELECT max(ocorrido_em) FROM auditoria WHERE seq > ?")) {
            ps.setLong(1, depoisDaOrdem);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                return rs.next() ? java.util.Optional.ofNullable(Jdbc.instante(rs.getString(1)))
                        : java.util.Optional.empty();
            }
        } catch (java.sql.SQLException e) {
            throw new ErroDePersistencia("falha ao ler a data mais recente da auditoria", e);
        }
    }

    @Override
    public long ultimaOrdem() {
        try (PreparedStatement ps = c.prepareStatement("SELECT IFNULL(max(seq), 0) FROM auditoria");
                java.sql.ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        } catch (java.sql.SQLException e) {
            throw new ErroDePersistencia("falha ao ler a auditoria", e);
        }
    }

    @Override
    public void registrar(EventoDeAuditoria e) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO auditoria (id, ocorrido_em, usuario_id, usuario_login, acao, objeto, objeto_id,
                                       antes, depois, motivo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            ps.setString(1, e.id());
            Jdbc.instante(ps, 2, e.ocorridoEm());
            texto(ps, 3, e.usuarioId());
            texto(ps, 4, e.usuarioLogin());
            ps.setString(5, e.acao().name());
            ps.setString(6, e.objeto().name());
            texto(ps, 7, e.objetoId());
            texto(ps, 8, JsonPlano.escrever(e.antes()));
            texto(ps, 9, JsonPlano.escrever(e.depois()));
            texto(ps, 10, e.motivo());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new ErroDePersistencia("falha ao gravar a auditoria: " + ex.getMessage(), ex);
        }
    }

    @Override
    public List<EventoDeAuditoria> listar(FiltroDeAuditoria f) {
        StringBuilder sql = new StringBuilder("SELECT * FROM auditoria WHERE 1 = 1");
        List<String> parametros = new ArrayList<>();
        if (f.objeto() != null) {
            sql.append(" AND objeto = ?");
            parametros.add(f.objeto().name());
        }
        if (f.objetoId() != null) {
            sql.append(" AND objeto_id = ?");
            parametros.add(f.objetoId());
        }
        if (f.usuarioId() != null) {
            sql.append(" AND usuario_id = ?");
            parametros.add(f.usuarioId());
        }
        if (!f.acoes().isEmpty()) {
            sql.append(" AND acao IN (").append(String.join(", ", java.util.Collections.nCopies(f.acoes().size(), "?")))
                    .append(")");
            f.acoes().stream().map(Enum::name).sorted().forEach(parametros::add);
        }
        if (f.de() != null) {
            sql.append(" AND ocorrido_em >= ?");
            parametros.add(Jdbc.formatar(f.de()));
        }
        if (f.ate() != null) {
            sql.append(" AND ocorrido_em < ?");
            parametros.add(Jdbc.formatar(f.ate()));
        }
        sql.append(f.maisAntigosPrimeiro() ? " ORDER BY seq" : " ORDER BY seq DESC").append(" LIMIT ").append(f.limite());
        try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < parametros.size(); i++) {
                ps.setString(i + 1, parametros.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<EventoDeAuditoria> lista = new ArrayList<>();
                while (rs.next()) {
                    lista.add(new EventoDeAuditoria(rs.getString("id"), Jdbc.instante(rs.getString("ocorrido_em")),
                            rs.getString("usuario_id"), rs.getString("usuario_login"),
                            AcaoAuditada.valueOf(rs.getString("acao")), ObjetoAuditado.valueOf(rs.getString("objeto")),
                            rs.getString("objeto_id"), JsonPlano.ler(rs.getString("antes")),
                            JsonPlano.ler(rs.getString("depois")), rs.getString("motivo")));
                }
                return lista;
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar a auditoria", e);
        }
    }
}
