package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeBackups;
import gestormaterias.dominio.backup.RegistroDeBackup;
import gestormaterias.dominio.backup.TipoDeBackup;
import gestormaterias.dominio.backup.VerificacaoDeBackup;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class RepositorioDeBackupsSqlite implements RepositorioDeBackups {
    private static final String SELECAO = """
            SELECT b.backup_id, b.tipo, b.base_id, b.destino, b.arquivo, b.iniciado_em, b.concluido_em, b.estado,
                   b.tamanho, b.documentos, b.mensagem, u.login
              FROM backups b LEFT JOIN usuarios u ON u.id = b.solicitado_por
            """;

    private final Connection c;

    RepositorioDeBackupsSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public void registrar(RegistroDeBackup r, String usuarioId) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO backups (backup_id, tipo, base_id, destino, arquivo, iniciado_em, concluido_em, estado,
                                     tamanho, documentos, mensagem, solicitado_por)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            Jdbc.texto(ps, 1, r.backupId());
            ps.setString(2, r.tipo().name());
            Jdbc.texto(ps, 3, r.baseId());
            ps.setString(4, r.destino());
            Jdbc.texto(ps, 5, r.arquivo());
            Jdbc.instante(ps, 6, r.iniciadoEm());
            Jdbc.instante(ps, 7, r.concluidoEm());
            ps.setString(8, r.concluido() ? "CONCLUIDO" : "FALHOU");
            ps.setLong(9, r.tamanho());
            ps.setInt(10, r.documentos());
            Jdbc.texto(ps, 11, r.mensagem());
            Jdbc.texto(ps, 12, usuarioId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao registrar o backup", e);
        }
    }

    @Override
    public List<RegistroDeBackup> recentes(int limite) {
        return consultar(SELECAO + " ORDER BY b.seq DESC LIMIT " + Math.max(1, limite));
    }

    @Override
    public Optional<RegistroDeBackup> ultimoConcluido() {
        return consultar(SELECAO + " WHERE b.estado = 'CONCLUIDO' ORDER BY b.seq DESC LIMIT 1").stream().findFirst();
    }

    private List<RegistroDeBackup> consultar(String sql) {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<RegistroDeBackup> lista = new ArrayList<>();
            while (rs.next()) {
                lista.add(new RegistroDeBackup(rs.getString(1), TipoDeBackup.valueOf(rs.getString(2)), rs.getString(3),
                        rs.getString(4), rs.getString(5), Jdbc.instante(rs.getString(6)), Jdbc.instante(rs.getString(7)),
                        "CONCLUIDO".equals(rs.getString(8)), rs.getLong(9), rs.getInt(10), rs.getString(11),
                        rs.getString(12)));
            }
            return lista;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler o histórico de backups", e);
        }
    }

    @Override
    public void registrarVerificacao(VerificacaoDeBackup v, String usuarioId) {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO verificacoes_de_backup (backup_id, arquivo, verificado_em, integro, problema, solicitado_por)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            ps.setString(1, v.backupId());
            ps.setString(2, v.arquivo());
            Jdbc.instante(ps, 3, v.verificadoEm());
            ps.setInt(4, v.integro() ? 1 : 0);
            Jdbc.texto(ps, 5, v.problema());
            Jdbc.texto(ps, 6, usuarioId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao registrar a verificação do backup", e);
        }
    }

    @Override
    public Map<String, VerificacaoDeBackup> ultimasVerificacoes() {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT v.backup_id, v.arquivo, v.verificado_em, v.integro, v.problema, u.login
                  FROM verificacoes_de_backup v LEFT JOIN usuarios u ON u.id = v.solicitado_por
                 WHERE v.seq = (SELECT max(seq) FROM verificacoes_de_backup x WHERE x.backup_id = v.backup_id)
                """); ResultSet rs = ps.executeQuery()) {
            Map<String, VerificacaoDeBackup> m = new HashMap<>();
            while (rs.next()) {
                m.put(rs.getString(1), new VerificacaoDeBackup(rs.getString(1), rs.getString(2),
                        Jdbc.instante(rs.getString(3)), rs.getInt(4) == 1, rs.getString(5), rs.getString(6)));
            }
            return m;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler as verificações de backup", e);
        }
    }
}
