package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeTextos;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.documentos.TextoDoPdf.Situacao;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class RepositorioDeTextosSqlite implements RepositorioDeTextos {
    private static final String ORIGINAIS = """
            SELECT documento_original AS d FROM materia_versoes WHERE documento_original IS NOT NULL
            UNION SELECT documento FROM rascunhos WHERE estado = 'ABERTO'
            UNION SELECT documento FROM leis WHERE documento IS NOT NULL
            """;
    private static final String PENDENTES = "FROM (" + ORIGINAIS + ") u WHERE NOT EXISTS"
            + " (SELECT 1 FROM textos_documentos t WHERE t.documento = u.d AND t.versao >= "
            + TextoDoPdf.VERSAO_DO_LEITOR + ")";

    private static final String AGUARDANDO_OCR = "FROM (" + ORIGINAIS + ") u JOIN textos_documentos t ON t.documento = u.d"
            + " WHERE t.versao >= " + TextoDoPdf.VERSAO_DO_LEITOR + " AND t.situacao IN ('SEM_TEXTO', 'PARCIAL')"
            + " AND (t.versao_ocr IS NULL OR t.versao_ocr < " + TextoDoPdf.VERSAO_DO_OCR + ")";

    private final Connection c;

    RepositorioDeTextosSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<TextoDoPdf> situacao(String documento) {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT situacao, paginas, paginas_com_texto, truncado, detalhe, versao, lido_em,
                       paginas_ocr, confianca_ocr, versao_ocr
                FROM textos_documentos WHERE documento = ?""")) {
            ps.setString(1, documento);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new TextoDoPdf(documento, Situacao.valueOf(rs.getString(1)), "", rs.getInt(2),
                        rs.getInt(3), rs.getInt(4) == 1, rs.getString(5), rs.getInt(6),
                        Jdbc.instante(rs.getString(7)), rs.getInt(8), inteiro(rs, 9), inteiro(rs, 10)));
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler a situação do texto do PDF", e);
        }
    }

    @Override
    public Optional<String> texto(String documento) {
        try (PreparedStatement ps = c.prepareStatement("SELECT texto FROM pesquisa_textos WHERE documento = ?")) {
            ps.setString(1, documento);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler o texto do PDF", e);
        }
    }

    @Override
    public void registrar(TextoDoPdf t) {
        try (PreparedStatement del = c.prepareStatement("DELETE FROM pesquisa_textos WHERE documento = ?");
                PreparedStatement ins = c.prepareStatement("""
                        INSERT INTO textos_documentos
                            (documento, situacao, paginas, paginas_com_texto, caracteres, truncado, detalhe, versao, lido_em,
                             paginas_ocr, confianca_ocr, versao_ocr)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (documento) DO UPDATE SET situacao = excluded.situacao,
                            paginas = excluded.paginas, paginas_com_texto = excluded.paginas_com_texto,
                            caracteres = excluded.caracteres, truncado = excluded.truncado,
                            detalhe = excluded.detalhe, versao = excluded.versao, lido_em = excluded.lido_em,
                            paginas_ocr = excluded.paginas_ocr, confianca_ocr = excluded.confianca_ocr,
                            versao_ocr = excluded.versao_ocr
                        """);
                PreparedStatement fts = c.prepareStatement(
                        "INSERT INTO pesquisa_textos (documento, texto) VALUES (?, ?)")) {
            del.setString(1, t.documento());
            del.executeUpdate();
            ins.setString(1, t.documento());
            ins.setString(2, t.situacao().name());
            ins.setInt(3, t.paginas());
            ins.setInt(4, t.paginasComTexto());
            ins.setInt(5, t.texto().length());
            ins.setInt(6, t.truncado() ? 1 : 0);
            Jdbc.texto(ins, 7, t.detalhe());
            ins.setInt(8, t.versao());
            Jdbc.instante(ins, 9, t.lidoEm());
            ins.setInt(10, t.paginasPorOcr());
            inteiro(ins, 11, t.confiancaDoOcr());
            inteiro(ins, 12, t.versaoDoOcr());
            ins.executeUpdate();
            if (!t.texto().isEmpty()) {
                fts.setString(1, t.documento());
                fts.setString(2, t.texto());
                fts.executeUpdate();
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar o texto do PDF: " + e.getMessage(), e);
        }
    }

    @Override
    public List<String> pendentes(int limite) {
        return listar("SELECT u.d " + PENDENTES + " ORDER BY u.d LIMIT ?", limite);
    }

    @Override
    public List<String> aguardandoOcr(int limite) {
        return listar("SELECT u.d " + AGUARDANDO_OCR + " ORDER BY u.d LIMIT ?", limite);
    }

    @Override
    public int contarAguardandoOcr() {
        try (PreparedStatement ps = c.prepareStatement("SELECT count(*) " + AGUARDANDO_OCR);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao contar PDFs aguardando OCR", e);
        }
    }

    private static Integer inteiro(ResultSet rs, int i) throws SQLException {
        int v = rs.getInt(i);
        return rs.wasNull() ? null : v;
    }

    private static void inteiro(PreparedStatement ps, int i, Integer v) throws SQLException {
        if (v == null) {
            ps.setNull(i, java.sql.Types.INTEGER);
        } else {
            ps.setInt(i, v);
        }
    }

    private List<String> listar(String sql, int limite) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, limite);
            List<String> r = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    r.add(rs.getString(1));
                }
            }
            return r;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao listar PDFs sem texto lido", e);
        }
    }

    @Override
    public int contarPendentes() {
        try (PreparedStatement ps = c.prepareStatement("SELECT count(*) " + PENDENTES);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao contar PDFs sem texto lido", e);
        }
    }

    @Override
    public Map<Situacao, Integer> resumo() {
        Map<Situacao, Integer> r = new EnumMap<>(Situacao.class);
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT t.situacao, count(*)
                FROM materias m
                JOIN materia_versoes v ON v.materia_id = m.id AND v.versao = m.versao_vigente
                JOIN textos_documentos t ON t.documento = v.documento_original
                WHERE m.estado = 'PROTOCOLADA'
                GROUP BY t.situacao""");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                r.put(Situacao.valueOf(rs.getString(1)), rs.getInt(2));
            }
            return r;
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao resumir os textos dos PDFs", e);
        }
    }
}
