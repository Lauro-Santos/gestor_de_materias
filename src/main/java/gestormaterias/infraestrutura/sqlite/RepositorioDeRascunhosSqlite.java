package gestormaterias.infraestrutura.sqlite;

import static gestormaterias.infraestrutura.sqlite.Jdbc.texto;

import gestormaterias.aplicacao.portas.RepositorioDeRascunhos;
import gestormaterias.dominio.rascunhos.EstadoRascunho;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class RepositorioDeRascunhosSqlite implements RepositorioDeRascunhos {
    private static final String COLUNAS = "id, documento, nome_arquivo, tipo_id, ementa, estado, materia_id,"
            + " criado_por, criado_em, alterado_em, selo";

    private final Connection c;

    RepositorioDeRascunhosSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Rascunho> buscar(String id) {
        List<Rascunho> l = carregar("WHERE id = ?", id);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.getFirst());
    }

    @Override
    public Optional<Rascunho> abertoComDocumento(String hash, String usuarioId) {
        List<Rascunho> l = carregar("WHERE documento = ? AND criado_por = ? AND estado = 'ABERTO'", hash, usuarioId);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.getFirst());
    }

    @Override
    public List<Rascunho> abertos(String usuarioId) {
        return carregar("WHERE criado_por = ? AND estado = 'ABERTO' ORDER BY alterado_em DESC, id", usuarioId);
    }

    @Override
    public void salvar(Rascunho r) {
        try {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO rascunhos (" + COLUNAS + ")"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                    + " ON CONFLICT (id) DO UPDATE SET tipo_id = excluded.tipo_id, ementa = excluded.ementa,"
                    + " selo = excluded.selo,"
                    + " estado = excluded.estado, materia_id = excluded.materia_id, alterado_em = excluded.alterado_em")) {
                ps.setString(1, r.id());
                ps.setString(2, r.documentoHash());
                ps.setString(3, r.nomeArquivo());
                texto(ps, 4, r.tipoId().orElse(null));
                texto(ps, 5, r.ementa().orElse(null));
                ps.setString(6, r.estado().name());
                texto(ps, 7, r.materiaId().orElse(null));
                ps.setString(8, r.criadoPor());
                Jdbc.instante(ps, 9, r.criadoEm());
                Jdbc.instante(ps, 10, r.alteradoEm());
                ps.setString(11, r.selo().codigo());
                ps.executeUpdate();
            }
            if (r.estado() != EstadoRascunho.ABERTO) {
                return; // autores ficam como estavam no encerramento
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM rascunho_autores WHERE rascunho_id = ?")) {
                ps.setString(1, r.id());
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO rascunho_autores (rascunho_id, ordem, autor_id) VALUES (?, ?, ?)")) {
                int ordem = 1;
                for (String autorId : r.autorIds()) {
                    ps.setString(1, r.id());
                    ps.setInt(2, ordem++);
                    ps.setString(3, autorId);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar o rascunho: " + e.getMessage(), e);
        }
    }

    private List<Rascunho> carregar(String filtro, String... parametros) {
        record Linha(String id, String documento, String nome, String tipoId, String ementa, EstadoRascunho estado,
                String materiaId, String criadoPor, String criadoEm, String alteradoEm, String selo) {}
        try {
            List<Linha> linhas = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS + " FROM rascunhos " + filtro)) {
                for (int i = 0; i < parametros.length; i++) {
                    ps.setString(i + 1, parametros[i]);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        linhas.add(new Linha(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                                rs.getString(5), EstadoRascunho.valueOf(rs.getString(6)), rs.getString(7),
                                rs.getString(8), rs.getString(9), rs.getString(10), rs.getString(11)));
                    }
                }
            }
            List<Rascunho> lista = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT autor_id FROM rascunho_autores WHERE rascunho_id = ? ORDER BY ordem")) {
                for (Linha l : linhas) {
                    ps.setString(1, l.id());
                    List<String> autores = new ArrayList<>();
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            autores.add(rs.getString(1));
                        }
                    }
                    lista.add(Rascunho.reconstituir(l.id(), l.documento(), l.nome(), l.tipoId(), l.ementa(), autores,
                            l.estado(), l.materiaId(), l.criadoPor(), Jdbc.instante(l.criadoEm()),
                            Jdbc.instante(l.alteradoEm()), ConfiguracaoDoSelo.ler(l.selo())));
                }
            }
            return lista;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao carregar rascunhos", e);
        }
    }
}
