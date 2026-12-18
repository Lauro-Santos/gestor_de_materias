package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeVetores;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class RepositorioDeVetoresSqlite implements RepositorioDeVetores {
    /** Parâmetros por consulta: bem abaixo do limite do SQLite. */
    private static final int LOTE = 500;

    private final Connection c;

    RepositorioDeVetoresSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Map<String, float[]> buscar(String modelo, Collection<String> hashes) {
        Map<String, float[]> m = new HashMap<>();
        List<String> todos = new ArrayList<>(hashes);
        try {
            for (int ini = 0; ini < todos.size(); ini += LOTE) {
                List<String> lote = todos.subList(ini, Math.min(todos.size(), ini + LOTE));
                String sql = "SELECT hash_texto, vetor FROM vetores_de_texto WHERE modelo = ? AND hash_texto IN ("
                        + String.join(",", java.util.Collections.nCopies(lote.size(), "?")) + ")";
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setString(1, modelo);
                    for (int i = 0; i < lote.size(); i++) {
                        ps.setString(i + 2, lote.get(i));
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            m.put(rs.getString(1), deBytes(rs.getBytes(2)));
                        }
                    }
                }
            }
            return m;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler os vetores das ementas", e);
        }
    }

    @Override
    public void guardar(String modelo, String hash, float[] vetor, Instant em) {
        try (PreparedStatement ps = c.prepareStatement("INSERT OR REPLACE INTO vetores_de_texto "
                + "(modelo, hash_texto, dimensao, vetor, criado_em) VALUES (?, ?, ?, ?, ?)")) {
            ps.setString(1, modelo);
            ps.setString(2, hash);
            ps.setInt(3, vetor.length);
            ps.setBytes(4, emBytes(vetor));
            ps.setString(5, em.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao guardar o vetor da ementa", e);
        }
    }

    static byte[] emBytes(float[] v) {
        ByteBuffer b = ByteBuffer.allocate(4 * v.length).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : v) {
            b.putFloat(f);
        }
        return b.array();
    }

    static float[] deBytes(byte[] bytes) {
        ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] v = new float[bytes.length / 4];
        for (int i = 0; i < v.length; i++) {
            v[i] = b.getFloat();
        }
        return v;
    }
}
