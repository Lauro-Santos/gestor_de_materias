package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeRelatorios;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class RepositorioDeRelatoriosSqlite implements RepositorioDeRelatorios {
    private static final int LOTE = 500;

    private final Connection c;

    RepositorioDeRelatoriosSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public List<Reutilizacao> reutilizacoes(Integer exercicio, Instant de, Instant ate) {
        StringBuilder sql = new StringBuilder("""
                SELECT n.id, s.exercicio, s.tipo_id, n.numero, n.materia_id, n.motivo, n.estado,
                       n.confirmada_em, n.encerrada_em, n.motivo_encerramento,
                       (SELECT a.usuario_login FROM auditoria a
                         WHERE a.objeto = 'MATERIA' AND a.objeto_id = n.materia_id
                           AND a.acao IN ('MATERIA_PROTOCOLADA', 'MATERIA_CORRIGIDA') AND a.ocorrido_em >= n.reservada_em
                         ORDER BY a.seq LIMIT 1) AS login,
                       (SELECT u.nome FROM auditoria a JOIN usuarios u ON u.id = a.usuario_id
                         WHERE a.objeto = 'MATERIA' AND a.objeto_id = n.materia_id
                           AND a.acao IN ('MATERIA_PROTOCOLADA', 'MATERIA_CORRIGIDA') AND a.ocorrido_em >= n.reservada_em
                         ORDER BY a.seq LIMIT 1) AS nome,
                       (SELECT count(*) FROM numeracoes o
                         WHERE o.sequencia_id = n.sequencia_id AND o.numero = n.numero AND o.id <> n.id
                           AND o.materia_id <> n.materia_id AND o.confirmada_em IS NOT NULL
                           AND o.confirmada_em < n.confirmada_em) AS anteriores
                  FROM numeracoes n JOIN sequencias s ON s.id = n.sequencia_id
                 WHERE n.origem = 'MANUAL' AND n.estado IN ('VIGENTE', 'LIBERADA') AND n.confirmada_em IS NOT NULL
                """);
        List<String> p = new ArrayList<>();
        if (exercicio != null) {
            sql.append(" AND s.exercicio = ").append(exercicio.intValue());
        }
        if (de != null) {
            sql.append(" AND n.confirmada_em >= ?");
            p.add(Jdbc.formatar(de));
        }
        if (ate != null) {
            sql.append(" AND n.confirmada_em < ?");
            p.add(Jdbc.formatar(ate));
        }
        sql.append(" ORDER BY n.confirmada_em, s.tipo_id IS NOT NULL, n.numero");
        try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < p.size(); i++) {
                ps.setString(i + 1, p.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Reutilizacao> lista = new ArrayList<>();
                while (rs.next()) {
                    String login = rs.getString("login");
                    lista.add(new Reutilizacao(rs.getString("id"), rs.getInt("exercicio"), rs.getString("tipo_id"),
                            rs.getInt("numero"), rs.getString("materia_id"), rs.getString("motivo"),
                            "VIGENTE".equals(rs.getString("estado")), Jdbc.instante(rs.getString("confirmada_em")),
                            Jdbc.instante(rs.getString("encerrada_em")), rs.getString("motivo_encerramento"),
                            login == null ? Optional.empty() : Optional.of(new Responsavel(login, rs.getString("nome"))),
                            rs.getInt("anteriores")));
                }
                return lista;
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao consultar os números escolhidos manualmente", e);
        }
    }

    @Override
    public Map<String, List<Responsavel>> responsaveisPelasCorrecoes(Collection<String> materiaIds) {
        Map<String, List<Responsavel>> mapa = new HashMap<>();
        List<String> ids = new ArrayList<>(materiaIds);
        for (int i = 0; i < ids.size(); i += LOTE) {
            List<String> lote = ids.subList(i, Math.min(ids.size(), i + LOTE));
            String sql = """
                    SELECT a.objeto_id, a.usuario_login, u.nome FROM auditoria a LEFT JOIN usuarios u ON u.id = a.usuario_id
                     WHERE a.objeto = 'MATERIA' AND a.acao = 'MATERIA_CORRIGIDA' AND a.objeto_id IN (%s)
                     ORDER BY a.seq
                    """.formatted(String.join(", ", Collections.nCopies(lote.size(), "?")));
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (int j = 0; j < lote.size(); j++) {
                    ps.setString(j + 1, lote.get(j));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        mapa.computeIfAbsent(rs.getString(1), k -> new ArrayList<>())
                                .add(new Responsavel(rs.getString(2), rs.getString(3)));
                    }
                }
            } catch (SQLException e) {
                throw new ErroDePersistencia("falha ao consultar os responsáveis pelas correções", e);
            }
        }
        return mapa;
    }
}
