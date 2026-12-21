package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeLeis;
import gestormaterias.dominio.acervo.DadosDaLei;
import gestormaterias.dominio.acervo.FiltroDeLeis;
import gestormaterias.dominio.acervo.Lei;
import gestormaterias.dominio.acervo.SituacaoDaLei;
import gestormaterias.dominio.acervo.TipoNormativo;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class RepositorioDeLeisSqlite implements RepositorioDeLeis {
    private static final String COLUNAS = """
            l.id, l.jurisdicao, l.tipo, l.numero, l.ano, l.ementa, l.publicacao, l.situacao, l.nota_situacao,
            l.link, l.documento, l.nome_arquivo, l.fonte, l.cadastrada_por, l.cadastrada_em, l.alterada_em""";

    private final Connection c;

    RepositorioDeLeisSqlite(Connection c) {
        this.c = c;
    }

    @Override
    public Optional<Lei> buscar(String id) {
        return uma("SELECT " + COLUNAS + " FROM leis l WHERE l.id = ?", id);
    }

    @Override
    public Optional<Lei> porChave(String chave) {
        String[] p = chave.split("\\|", -1);
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS
                + " FROM leis l WHERE l.jurisdicao_chave = ? AND l.tipo = ? AND l.numero = ? AND l.ano = ?")) {
            ps.setString(1, p[0]);
            ps.setString(2, p[1]);
            ps.setInt(3, Integer.parseInt(p[2]));
            ps.setInt(4, Integer.parseInt(p[3]));
            return primeira(ps);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler a lei", e);
        }
    }

    @Override
    public Optional<Lei> porDocumento(String hash) {
        return uma("SELECT " + COLUNAS + " FROM leis l WHERE l.documento = ?", hash);
    }

    private Optional<Lei> uma(String sql, String parametro) {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, parametro);
            return primeira(ps);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler a lei", e);
        }
    }

    private static Optional<Lei> primeira(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(ler(rs)) : Optional.empty();
        }
    }

    private static Lei ler(ResultSet rs) throws SQLException {
        String publicacao = rs.getString(7);
        DadosDaLei d = new DadosDaLei(rs.getString(2), TipoNormativo.valueOf(rs.getString(3)), rs.getInt(4),
                rs.getInt(5), rs.getString(6), publicacao == null ? null : LocalDate.parse(publicacao),
                SituacaoDaLei.valueOf(rs.getString(8)), rs.getString(9), rs.getString(10));
        return new Lei(rs.getString(1), d, rs.getString(11), rs.getString(12), rs.getString(13), rs.getString(14),
                Jdbc.instante(rs.getString(15)), Jdbc.instante(rs.getString(16)));
    }

    @Override
    public void salvar(Lei lei) {
        DadosDaLei d = lei.dados();
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO leis (id, jurisdicao, jurisdicao_chave, tipo, numero, ano, ementa, publicacao, situacao,
                    nota_situacao, link, documento, nome_arquivo, fonte, cadastrada_por, cadastrada_em, alterada_em)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET jurisdicao = excluded.jurisdicao,
                    jurisdicao_chave = excluded.jurisdicao_chave, tipo = excluded.tipo, numero = excluded.numero,
                    ano = excluded.ano, ementa = excluded.ementa, publicacao = excluded.publicacao,
                    situacao = excluded.situacao, nota_situacao = excluded.nota_situacao, link = excluded.link,
                    documento = excluded.documento, nome_arquivo = excluded.nome_arquivo,
                    alterada_em = excluded.alterada_em
                """)) {
            ps.setString(1, lei.id());
            ps.setString(2, d.jurisdicao());
            ps.setString(3, DadosDaLei.chaveDaJurisdicao(d.jurisdicao()));
            ps.setString(4, d.tipo().name());
            ps.setInt(5, d.numero());
            ps.setInt(6, d.ano());
            ps.setString(7, d.ementa());
            Jdbc.texto(ps, 8, d.publicacao() == null ? null : d.publicacao().toString());
            ps.setString(9, d.situacao().name());
            Jdbc.texto(ps, 10, d.notaDaSituacao());
            Jdbc.texto(ps, 11, d.link());
            Jdbc.texto(ps, 12, lei.documento());
            Jdbc.texto(ps, 13, lei.nomeArquivo());
            ps.setString(14, lei.fonte());
            ps.setString(15, lei.cadastradaPor());
            Jdbc.instante(ps, 16, lei.cadastradaEm());
            Jdbc.instante(ps, 17, lei.alteradaEm());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao gravar a lei", e);
        }
        tirarDoIndice(lei.id());
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO pesquisa_leis (lei, identificacao, ementa) VALUES (?, ?, ?)")) {
            ps.setString(1, lei.id());
            ps.setString(2, d.identificacao() + " " + d.tipo().sigla() + " " + d.numero() + "/" + d.ano());
            ps.setString(3, d.ementa());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao indexar a lei", e);
        }
    }

    private void tirarDoIndice(String id) {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM pesquisa_leis WHERE lei = ?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao atualizar o índice das leis", e);
        }
    }

    @Override
    public void excluir(String id) {
        tirarDoIndice(id);
        Jdbc.excluir(c, "DELETE FROM leis WHERE id = ?", id);
    }

    @Override
    public List<Lei> todas() {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS
                + " FROM leis l ORDER BY l.ano DESC, l.numero DESC, l.tipo")) {
            return lista(ps);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler as leis", e);
        }
    }

    private static List<Lei> lista(PreparedStatement ps) throws SQLException {
        List<Lei> l = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                l.add(ler(rs));
            }
        }
        return l;
    }

    @Override
    public int contar() {
        try (PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM leis");
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao contar as leis", e);
        }
    }

    @Override
    public Resultado pesquisar(FiltroDeLeis f, int limite, int deslocamento) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> p = new ArrayList<>();
        if (f.tipo() != null) {
            where.append(" AND l.tipo = ?");
            p.add(f.tipo().name());
        }
        if (f.numero() != null) {
            where.append(" AND l.numero = ?");
            p.add(f.numero());
        }
        if (f.anoDe() != null) {
            where.append(" AND l.ano >= ?");
            p.add(f.anoDe());
        }
        if (f.anoAte() != null) {
            where.append(" AND l.ano <= ?");
            p.add(f.anoAte());
        }
        if (f.situacao() != null) {
            where.append(" AND l.situacao = ?");
            p.add(f.situacao().name());
        }
        Optional<String> consulta = f.consulta();
        if (f.palavras() != null && consulta.isEmpty()) {
            return new Resultado(List.of(), 0, Map.of());
        }
        if (consulta.isPresent()) {
            where.append(" AND (l.id IN (SELECT lei FROM pesquisa_leis WHERE pesquisa_leis MATCH ?)");
            p.add(consulta.get());
            if (f.tambemNoTexto()) {
                where.append(" OR l.documento IN (SELECT documento FROM pesquisa_textos WHERE pesquisa_textos MATCH ?)");
                p.add(consulta.get());
            }
            where.append(')');
        }
        try {
            int total;
            try (PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM leis l" + where)) {
                definir(ps, p);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getInt(1);
                }
            }
            List<Lei> leis;
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUNAS + " FROM leis l" + where
                    + " ORDER BY l.ano DESC, l.numero DESC, l.tipo LIMIT ? OFFSET ?")) {
                List<Object> q = new ArrayList<>(p);
                q.add(limite);
                q.add(deslocamento);
                definir(ps, q);
                leis = lista(ps);
            }
            Map<String, String> trechos = new HashMap<>();
            if (consulta.isPresent() && f.tambemNoTexto()) {
                for (Lei l : leis) {
                    if (l.documento() != null) {
                        trecho(l.documento(), consulta.get()).ifPresent(t -> trechos.put(l.id(), t));
                    }
                }
            }
            return new Resultado(leis, total, trechos);
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao pesquisar as leis", e);
        }
    }

    private Optional<String> trecho(String documento, String consulta) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT snippet(pesquisa_textos, 1, '[', ']', '…', 16)"
                + " FROM pesquisa_textos WHERE pesquisa_textos MATCH ? AND documento = ?")) {
            ps.setString(1, consulta);
            ps.setString(2, documento);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getString(1) != null
                        ? Optional.of(rs.getString(1).replaceAll("\\s+", " ").strip()) : Optional.empty();
            }
        }
    }

    private static void definir(PreparedStatement ps, List<Object> p) throws SQLException {
        for (int i = 0; i < p.size(); i++) {
            Object v = p.get(i);
            if (v instanceof Integer n) {
                ps.setInt(i + 1, n);
            } else {
                ps.setString(i + 1, (String) v);
            }
        }
    }
}
