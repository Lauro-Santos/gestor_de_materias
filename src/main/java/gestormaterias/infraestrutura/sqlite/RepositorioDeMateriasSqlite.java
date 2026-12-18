package gestormaterias.infraestrutura.sqlite;

import static gestormaterias.infraestrutura.sqlite.Jdbc.instante;
import static gestormaterias.infraestrutura.sqlite.Jdbc.texto;

import gestormaterias.aplicacao.portas.RepositorioDeMaterias;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.FormaDeEntrega;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

final class RepositorioDeMateriasSqlite implements RepositorioDeMaterias {
    private final Connection c;

    RepositorioDeMateriasSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Materia> buscar(String id) {
        List<Materia> l = carregar("WHERE m.id = ?", ps -> ps.setString(1, id));
        return l.isEmpty() ? Optional.empty() : Optional.of(l.getFirst());
    }

    @Override
    public List<Materia> listar(int exercicio) {
        return carregar("""
                JOIN materia_versoes vv ON vv.materia_id = m.id AND vv.versao = m.versao_vigente
                WHERE vv.exercicio = ?
                ORDER BY vv.numero_geral, m.criada_em
                """, ps -> ps.setInt(1, exercicio));
    }

    @Override
    public List<Materia> buscarVarios(List<String> ids) {
        Map<String, Materia> porId = new java.util.HashMap<>();
        for (int i = 0; i < ids.size(); i += LOTE) {
            List<String> lote = ids.subList(i, Math.min(ids.size(), i + LOTE));
            String marcadores = String.join(",", java.util.Collections.nCopies(lote.size(), "?"));
            for (Materia m : carregar("WHERE m.id IN (" + marcadores + ")", ps -> {
                for (int j = 0; j < lote.size(); j++) {
                    ps.setString(j + 1, lote.get(j));
                }
            })) {
                porId.put(m.id(), m);
            }
        }
        List<Materia> l = new ArrayList<>(ids.size());
        for (String id : ids) {
            Materia m = porId.get(id);
            if (m != null) {
                l.add(m);
            }
        }
        return l;
    }

    /** Matérias por consulta: abaixo do limite de parâmetros do SQLite, com folga. */
    private static final int LOTE = 500;

    @Override
    public Optional<Materia> vigenteComDocumento(String hash) {
        List<Materia> l = carregar("JOIN documentos_vigentes dv ON dv.materia_id = m.id WHERE dv.documento = ?",
                ps -> ps.setString(1, hash));
        return l.isEmpty() ? Optional.empty() : Optional.of(l.getFirst());
    }

    @Override
    public void salvar(Materia m) {
        try {
            int gravadas = versoesGravadas(m.id());
            try (PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO materias (id, estado, versao_vigente, criada_em, cancelada_em, motivo_cancelamento)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (id) DO UPDATE SET
                        estado = excluded.estado,
                        versao_vigente = excluded.versao_vigente,
                        cancelada_em = excluded.cancelada_em,
                        motivo_cancelamento = excluded.motivo_cancelamento
                    WHERE estado IS NOT excluded.estado OR versao_vigente IS NOT excluded.versao_vigente
                    """)) {
                ps.setString(1, m.id());
                ps.setString(2, m.estado().name());
                ps.setInt(3, m.vigente().versao());
                instante(ps, 4, m.criadaEm());
                instante(ps, 5, m.canceladaEm().orElse(null));
                texto(ps, 6, m.motivoCancelamento().orElse(null));
                ps.executeUpdate();
            }
            for (VersaoDaMateria v : m.versoes()) {
                if (v.versao() > gravadas) {
                    inserirVersao(m.id(), v);
                }
            }
            RepositorioDePesquisaSqlite.indexar(c, m.id()); // mesma transação (§11)
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar a matéria: " + e.getMessage(), e);
        }
    }

    private int versoesGravadas(String materiaId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT IFNULL(MAX(versao), 0) FROM materia_versoes WHERE materia_id = ?")) {
            ps.setString(1, materiaId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private void inserirVersao(String materiaId, VersaoDaMateria v) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO materia_versoes (materia_id, versao, exercicio, tipo_id, tipo_nome, tipo_sigla,
                    numero_geral, atribuicao_geral_id, numero_materia, atribuicao_materia_id,
                    ementa, data_oficial, campos_alterados, motivo, criada_em,
                    documento_original, nome_arquivo_original, documento_protocolado, forma_entrega, selo,
                    dados_institucionais_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            ps.setString(1, materiaId);
            ps.setInt(2, v.versao());
            ps.setInt(3, v.exercicio());
            ps.setString(4, v.tipoId());
            ps.setString(5, v.tipoNome());
            texto(ps, 6, v.tipoSigla());
            ps.setInt(7, v.numeroGeral());
            ps.setString(8, v.atribuicaoGeralId());
            ps.setInt(9, v.numeroMateria());
            ps.setString(10, v.atribuicaoMateriaId());
            ps.setString(11, v.ementa());
            instante(ps, 12, v.dataOficial());
            texto(ps, 13, v.camposAlterados().isEmpty() ? null
                    : EnumSet.copyOf(v.camposAlterados()).stream().map(Enum::name).collect(Collectors.joining(",")));
            texto(ps, 14, v.motivo());
            instante(ps, 15, v.criadaEm());
            texto(ps, 16, v.documentoOriginal());
            texto(ps, 17, v.nomeArquivoOriginal());
            texto(ps, 18, v.documentoProtocolado());
            texto(ps, 19, v.formaDeEntrega() == null ? null : v.formaDeEntrega().name());
            texto(ps, 20, v.selo() == null ? null : v.selo().codigo());
            if (v.dadosInstitucionaisId() == null) {
                ps.setNull(21, java.sql.Types.INTEGER);
            } else {
                ps.setLong(21, v.dadosInstitucionaisId());
            }
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO versao_autores (materia_id, versao, ordem, autor_id, autor_nome) VALUES (?, ?, ?, ?, ?)")) {
            int ordem = 1;
            for (AutorDaVersao a : v.autores()) {
                ps.setString(1, materiaId);
                ps.setInt(2, v.versao());
                ps.setInt(3, ordem++);
                ps.setString(4, a.autorId());
                ps.setString(5, a.nome());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static FormaDeEntrega forma(String s) {
        return s == null ? null : FormaDeEntrega.valueOf(s);
    }

    private static ConfiguracaoDoSelo selo(String s) {
        return s == null ? null : ConfiguracaoDoSelo.ler(s);
    }

    @FunctionalInterface
    private interface Parametros {
        void aplicar(PreparedStatement ps) throws SQLException;
    }

    /** Carrega matérias com todas as versões e autores, em três consultas. */
    private List<Materia> carregar(String filtro, Parametros parametros) {
        try {
            record Cabecalho(String id, EstadoMateria estado, java.time.Instant criadaEm,
                    java.time.Instant canceladaEm, String motivo) {}
            Map<String, Cabecalho> cabecalhos = new LinkedHashMap<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT m.id, m.estado, m.criada_em, m.cancelada_em,"
                    + " m.motivo_cancelamento FROM materias m " + filtro)) {
                parametros.aplicar(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        cabecalhos.put(rs.getString(1), new Cabecalho(rs.getString(1),
                                EstadoMateria.valueOf(rs.getString(2)), Jdbc.instante(rs.getString(3)),
                                Jdbc.instante(rs.getString(4)), rs.getString(5)));
                    }
                }
            }
            if (cabecalhos.isEmpty()) {
                return List.of();
            }
            String marcadores = String.join(",", java.util.Collections.nCopies(cabecalhos.size(), "?"));

            Map<String, List<AutorDaVersao>> autores = new LinkedHashMap<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT materia_id, versao, autor_id, autor_nome"
                    + " FROM versao_autores WHERE materia_id IN (" + marcadores + ") ORDER BY materia_id, versao, ordem")) {
                int i = 1;
                for (String id : cabecalhos.keySet()) {
                    ps.setString(i++, id);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        autores.computeIfAbsent(rs.getString(1) + "#" + rs.getInt(2), k -> new ArrayList<>())
                                .add(new AutorDaVersao(rs.getString(3), rs.getString(4)));
                    }
                }
            }

            Map<String, List<VersaoDaMateria>> versoes = new LinkedHashMap<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM materia_versoes"
                    + " WHERE materia_id IN (" + marcadores + ") ORDER BY materia_id, versao")) {
                int i = 1;
                for (String id : cabecalhos.keySet()) {
                    ps.setString(i++, id);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String mid = rs.getString("materia_id");
                        int versao = rs.getInt("versao");
                        String campos = rs.getString("campos_alterados");
                        Set<CampoCorrigivel> alterados = campos == null ? Set.of()
                                : Arrays.stream(campos.split(",")).map(CampoCorrigivel::valueOf)
                                        .collect(Collectors.toCollection(() -> EnumSet.noneOf(CampoCorrigivel.class)));
                        versoes.computeIfAbsent(mid, k -> new ArrayList<>()).add(new VersaoDaMateria(
                                versao, rs.getInt("exercicio"), rs.getString("tipo_id"), rs.getString("tipo_nome"),
                                rs.getString("tipo_sigla"), rs.getInt("numero_geral"), rs.getString("atribuicao_geral_id"),
                                rs.getInt("numero_materia"), rs.getString("atribuicao_materia_id"), rs.getString("ementa"),
                                autores.getOrDefault(mid + "#" + versao, List.of()),
                                Jdbc.instante(rs.getString("data_oficial")), rs.getString("documento_original"),
                                rs.getString("nome_arquivo_original"), rs.getString("documento_protocolado"),
                                forma(rs.getString("forma_entrega")), selo(rs.getString("selo")),
                                rs.getObject("dados_institucionais_id") == null ? null : rs.getLong("dados_institucionais_id"),
                                alterados, rs.getString("motivo"),
                                Jdbc.instante(rs.getString("criada_em"))));
                    }
                }
            }

            List<Materia> lista = new ArrayList<>();
            for (Cabecalho h : cabecalhos.values()) {
                lista.add(Materia.reconstituir(h.id(), h.estado(), versoes.getOrDefault(h.id(), List.of()),
                        h.criadaEm(), h.canceladaEm(), h.motivo()));
            }
            return lista;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao carregar matérias", e);
        }
    }
}
