package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeSequencias;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.EstadoAtribuicao;
import gestormaterias.dominio.numeracao.OrigemAtribuicao;
import gestormaterias.dominio.numeracao.Sequencia;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * As atribuições são lidas na ordem de gravação ({@code rowid}), que preserva a cronologia
 * mesmo quando duas atribuições têm o mesmo instante.
 */
final class RepositorioDeSequenciasSqlite implements RepositorioDeSequencias {
    private static final String COLUNAS =
            "n.id, n.numero, n.materia_id, n.origem, n.motivo, n.estado, n.reservada_em, "
            + "n.confirmada_em, n.encerrada_em, n.motivo_encerramento, s.exercicio, s.tipo_id";

    private final Connection c;

    RepositorioDeSequenciasSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Sequencia carregar(Escopo escopo) {
        try {
            Long id = idDaSequencia(escopo);
            if (id == null) {
                return new Sequencia(escopo);
            }
            int maior;
            try (PreparedStatement ps = c.prepareStatement("SELECT maior_atribuido FROM sequencias WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    maior = rs.getInt(1);
                }
            }
            List<Atribuicao> atribuicoes = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS
                    + " FROM numeracoes n JOIN sequencias s ON s.id = n.sequencia_id"
                    + " WHERE n.sequencia_id = ? ORDER BY n.rowid")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        atribuicoes.add(lerAtribuicao(rs));
                    }
                }
            }
            return Sequencia.reconstituir(escopo, maior, atribuicoes);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao carregar a sequência " + escopo, e);
        }
    }

    @Override
    public void salvar(Sequencia s) {
        try {
            long id = garantirSequencia(s.escopo());
            // O contador sobe antes das atribuições: os gatilhos exigem número vigente <= contador.
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE sequencias SET maior_atribuido = ? WHERE id = ? AND maior_atribuido <> ?")) {
                ps.setInt(1, s.maiorAtribuido());
                ps.setLong(2, id);
                ps.setInt(3, s.maiorAtribuido());
                ps.executeUpdate();
            }
            // Encerramentos primeiro: numa correção, o número antigo deixa de ser vigente
            // antes de o novo passar a ser, respeitando os índices únicos parciais.
            List<Atribuicao> ordenadas = s.atribuicoes().stream()
                    .sorted(Comparator.comparing(a -> a.estado().ocupaNumero()))
                    .toList();
            try (PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO numeracoes (id, sequencia_id, numero, materia_id, origem, motivo, estado,
                                            reservada_em, confirmada_em, encerrada_em, motivo_encerramento)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (id) DO UPDATE SET
                        estado = excluded.estado,
                        confirmada_em = excluded.confirmada_em,
                        encerrada_em = excluded.encerrada_em,
                        motivo_encerramento = excluded.motivo_encerramento
                    WHERE estado IS NOT excluded.estado
                       OR confirmada_em IS NOT excluded.confirmada_em
                       OR encerrada_em IS NOT excluded.encerrada_em
                       OR motivo_encerramento IS NOT excluded.motivo_encerramento
                    """)) {
                for (Atribuicao a : ordenadas) {
                    ps.setString(1, a.id());
                    ps.setLong(2, id);
                    ps.setInt(3, a.numero());
                    ps.setString(4, a.materiaId());
                    ps.setString(5, a.origem().name());
                    texto(ps, 6, a.motivo().orElse(null));
                    ps.setString(7, a.estado().name());
                    ps.setString(8, a.reservadaEm().toString());
                    texto(ps, 9, a.confirmadaEm().map(Instant::toString).orElse(null));
                    texto(ps, 10, a.encerradaEm().map(Instant::toString).orElse(null));
                    texto(ps, 11, a.motivoEncerramento().orElse(null));
                    ps.executeUpdate();
                }
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar a sequência " + s.escopo() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<Atribuicao> reservasPendentes() {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS
                + " FROM numeracoes n JOIN sequencias s ON s.id = n.sequencia_id"
                + " WHERE n.estado = 'RESERVADA' ORDER BY n.rowid")) {
            List<Atribuicao> lista = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(lerAtribuicao(rs));
                }
            }
            return lista;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao listar reservas pendentes", e);
        }
    }

    private Long idDaSequencia(Escopo escopo) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM sequencias WHERE exercicio = ? AND IFNULL(tipo_id, '') = ?")) {
            ps.setInt(1, escopo.exercicio());
            ps.setString(2, escopo.tipo().orElse(""));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    private long garantirSequencia(Escopo escopo) throws SQLException {
        Long id = idDaSequencia(escopo);
        if (id != null) {
            return id;
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO sequencias (exercicio, tipo_id, maior_atribuido) VALUES (?, ?, 0) RETURNING id")) {
            ps.setInt(1, escopo.exercicio());
            texto(ps, 2, escopo.tipo().orElse(null));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static Atribuicao lerAtribuicao(ResultSet rs) throws SQLException {
        String tipo = rs.getString("tipo_id");
        int exercicio = rs.getInt("exercicio");
        Escopo escopo = tipo == null ? Escopo.geral(exercicio) : Escopo.materia(exercicio, tipo);
        return new Atribuicao(
                rs.getString("id"),
                escopo,
                rs.getInt("numero"),
                rs.getString("materia_id"),
                OrigemAtribuicao.valueOf(rs.getString("origem")),
                rs.getString("motivo"),
                EstadoAtribuicao.valueOf(rs.getString("estado")),
                Instant.parse(rs.getString("reservada_em")),
                instante(rs.getString("confirmada_em")),
                instante(rs.getString("encerrada_em")),
                rs.getString("motivo_encerramento"));
    }

    private static Instant instante(String s) {
        return s == null ? null : Instant.parse(s);
    }

    private static void texto(PreparedStatement ps, int i, String valor) throws SQLException {
        if (valor == null) {
            ps.setNull(i, Types.VARCHAR);
        } else {
            ps.setString(i, valor);
        }
    }
}
