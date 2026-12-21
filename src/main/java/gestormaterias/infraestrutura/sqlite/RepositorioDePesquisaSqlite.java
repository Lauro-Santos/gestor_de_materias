package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDePesquisa;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class RepositorioDePesquisaSqlite implements RepositorioDePesquisa {
    /** Refaz a entrada de uma matéria no índice textual a partir da versão vigente. */
    private static final String INDEXAR = """
            INSERT INTO pesquisa_materias (materia_id, identificacao, tipo, autores, ementa)
            SELECT m.id,
                   IFNULL(v.tipo_sigla || ' ', '') || printf('%03d/%d', v.numero_materia, v.exercicio)
                       || ' ' || printf('%03d/%d', v.numero_geral, v.exercicio),
                   v.tipo_nome,
                   (SELECT group_concat(autor_nome, '; ' ORDER BY ordem) FROM versao_autores
                    WHERE materia_id = m.id AND versao = v.versao),
                   v.ementa
            FROM materias m JOIN materia_versoes v ON v.materia_id = m.id AND v.versao = m.versao_vigente
            WHERE m.id = ?
            """;

    private final Connection c;

    RepositorioDePesquisaSqlite(Connection c) {
        this.c = c;
    }

    /** Chamado na gravação da matéria, na mesma transação. */
    static void indexar(Connection c, String materiaId) throws SQLException {
        try (PreparedStatement del = c.prepareStatement("DELETE FROM pesquisa_materias WHERE materia_id = ?");
                PreparedStatement ins = c.prepareStatement(INDEXAR)) {
            del.setString(1, materiaId);
            del.executeUpdate();
            ins.setString(1, materiaId);
            ins.executeUpdate();
        }
    }

    @Override
    public Resultado pesquisar(FiltroDeMaterias f, CalendarioInstitucional cal, int deslocamento, int limite) {
        List<Object> p = new ArrayList<>();
        StringBuilder from = new StringBuilder("""
                 FROM materias m
                 JOIN materia_versoes v ON v.materia_id = m.id AND v.versao = m.versao_vigente
                """);
        if (f.consultaTextual().isPresent()) {
            from.append(" JOIN (SELECT materia_id, bm25(pesquisa_materias) AS rel FROM pesquisa_materias"
                    + " WHERE pesquisa_materias MATCH ?) t ON t.materia_id = m.id\n");
            p.add(f.consultaTextual().get());
        }
        if (f.consultaDoTextoIntegral().isPresent()) {
            // Texto do PDF original da versão vigente (§11, pesquisa documental).
            from.append(" JOIN (SELECT documento, bm25(pesquisa_textos) AS rel FROM pesquisa_textos"
                    + " WHERE pesquisa_textos MATCH ?) tx ON tx.documento = v.documento_original\n");
            p.add(f.consultaDoTextoIntegral().get());
        }
        List<String> onde = new ArrayList<>();
        switch (f.situacao()) {
            case VIGENTES -> onde.add("m.estado = 'PROTOCOLADA'");
            case CANCELADAS -> onde.add("m.estado = 'CANCELADA'");
            case TODAS -> { }
        }
        igual(onde, p, "v.exercicio", f.exercicio());
        intervalo(onde, p, "v.numero_geral", f.geralDe(), f.geralAte());
        intervalo(onde, p, "v.numero_materia", f.materiaDe(), f.materiaAte());
        em(onde, p, "v.tipo_id", f.tipoIds());
        if (!f.autorIds().isEmpty()) {
            onde.add("EXISTS (SELECT 1 FROM versao_autores a WHERE a.materia_id = m.id AND a.versao = v.versao"
                    + " AND a.autor_id IN (" + marcadores(f.autorIds().size()) + "))");
            p.addAll(f.autorIds());
        }
        if (!f.protocoladoPor().isEmpty()) {
            // Quem protocolou está na auditoria, gravada na mesma transação do protocolo.
            onde.add("EXISTS (SELECT 1 FROM auditoria au WHERE au.objeto = 'MATERIA' AND au.objeto_id = m.id"
                    + " AND au.acao = 'MATERIA_PROTOCOLADA' AND au.usuario_id IN ("
                    + marcadores(f.protocoladoPor().size()) + "))");
            p.addAll(f.protocoladoPor());
        }
        if (f.dataDe() != null) {
            onde.add("v.data_oficial >= ?");
            p.add(Jdbc.formatar(inicio(f.dataDe(), cal)));
        }
        if (f.dataAte() != null) {
            onde.add("v.data_oficial < ?");
            p.add(Jdbc.formatar(inicio(f.dataAte().plusDays(1), cal)));
        }
        if (f.comCorrecao() != null) {
            onde.add(f.comCorrecao() ? "m.versao_vigente > 1" : "m.versao_vigente = 1");
        }
        if (f.comAssinatura() != null) {
            String assinada = "EXISTS (SELECT 1 FROM documentos d WHERE d.hash = v.documento_original"
                    + " AND d.assinaturas > 0)";
            onde.add(f.comAssinatura() ? assinada : "NOT " + assinada);
        }
        String where = onde.isEmpty() ? "" : " WHERE " + String.join(" AND ", onde);
        String ordem = switch (f.ordem()) {
            case RECENTES_PRIMEIRO -> "v.exercicio DESC, v.numero_geral DESC";
            case PROTOCOLO_GERAL -> "v.exercicio, v.numero_geral";
            case DATA_OFICIAL -> "v.data_oficial, v.exercicio, v.numero_geral";
            case IDENTIFICACAO -> "v.exercicio, IFNULL(v.tipo_sigla, v.tipo_nome), v.numero_materia, v.numero_geral";
            case RELEVANCIA -> (f.consultaTextual().isEmpty() ? "tx.rel"
                    : f.consultaDoTextoIntegral().isEmpty() ? "t.rel" : "t.rel + tx.rel")
                    + ", v.exercicio DESC, v.numero_geral DESC";
        };
        try {
            int total;
            try (PreparedStatement ps = c.prepareStatement("SELECT count(*)" + from + where)) {
                aplicar(ps, p);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getInt(1);
                }
            }
            List<String> ids = new ArrayList<>();
            Map<String, List<String>> documentos = new HashMap<>(); // cancelada e vigente podem ter o mesmo PDF
            try (PreparedStatement ps = c.prepareStatement("SELECT m.id, v.documento_original" + from + where + " ORDER BY " + ordem
                    + " LIMIT ? OFFSET ?")) {
                List<Object> pp = new ArrayList<>(p);
                pp.add(limite);
                pp.add(deslocamento);
                aplicar(ps, pp);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ids.add(rs.getString(1));
                        if (rs.getString(2) != null) {
                            documentos.computeIfAbsent(rs.getString(2), k -> new ArrayList<>()).add(rs.getString(1));
                        }
                    }
                }
            }
            Map<String, String> trechos = new HashMap<>();
            if (f.consultaDoTextoIntegral().isPresent() && !documentos.isEmpty()) {
                trechos = trechos(f.consultaDoTextoIntegral().get(), documentos);
            }
            return new Resultado(ids, total, trechos);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha na pesquisa: " + e.getMessage(), e);
        }
    }

    /** Trecho do texto de cada PDF da página, com as palavras encontradas entre colchetes. */
    private Map<String, String> trechos(String consulta, Map<String, List<String>> materiaPorDocumento) throws SQLException {
        Map<String, String> r = new HashMap<>();
        List<Object> p = new ArrayList<>();
        p.add(consulta);
        p.addAll(materiaPorDocumento.keySet());
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT documento, snippet(pesquisa_textos, 1, '[', ']', '…', " + PALAVRAS_DO_TRECHO + ")"
                        + " FROM pesquisa_textos WHERE pesquisa_textos MATCH ? AND documento IN ("
                        + marcadores(materiaPorDocumento.size()) + ")")) {
            aplicar(ps, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String trecho = rs.getString(2).replaceAll("\\s+", " ").strip();
                    for (String materia : materiaPorDocumento.get(rs.getString(1))) {
                        r.put(materia, trecho);
                    }
                }
            }
        }
        return r;
    }

    /** Tamanho do trecho mostrado no resultado, em palavras (REFERÊNCIA). */
    private static final int PALAVRAS_DO_TRECHO = 16;

    private static java.time.Instant inicio(LocalDate d, CalendarioInstitucional cal) {
        return d.atStartOfDay(cal.fuso()).toInstant();
    }

    private static void igual(List<String> onde, List<Object> p, String coluna, Integer valor) {
        if (valor != null) {
            onde.add(coluna + " = ?");
            p.add(valor);
        }
    }

    private static void intervalo(List<String> onde, List<Object> p, String coluna, Integer de, Integer ate) {
        if (de != null) {
            onde.add(coluna + " >= ?");
            p.add(de);
        }
        if (ate != null) {
            onde.add(coluna + " <= ?");
            p.add(ate);
        }
    }

    private static void em(List<String> onde, List<Object> p, String coluna, Collection<String> valores) {
        if (!valores.isEmpty()) {
            onde.add(coluna + " IN (" + marcadores(valores.size()) + ")");
            p.addAll(valores);
        }
    }

    private static String marcadores(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }

    private static void aplicar(PreparedStatement ps, List<Object> p) throws SQLException {
        for (int i = 0; i < p.size(); i++) {
            Object o = p.get(i);
            if (o instanceof Integer n) {
                ps.setInt(i + 1, n);
            } else {
                ps.setString(i + 1, (String) o);
            }
        }
    }
}
