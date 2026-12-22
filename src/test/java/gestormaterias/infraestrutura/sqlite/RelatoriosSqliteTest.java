package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.relatorios.FormatoDeRelatorio;
import gestormaterias.aplicacao.relatorios.Relatorio;
import gestormaterias.aplicacao.relatorios.ServicoDeRelatorios;
import gestormaterias.aplicacao.relatorios.TipoDeRelatorio;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Relatórios e exportação em PDF, CSV e XLSX, com banco real (§11, AC18). */
class RelatoriosSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    ServicoDeRelatorios rel;
    String pl, req, ana, bruno;
    Materia praca, iluminacao, hortas, poda, lei2027;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        rel = amb.s.relatorios();
        amb.s.instituicao().alterar(adm, new DadosInstitucionais("Câmara Municipal de Exemplo", "Secretaria Legislativa",
                "Exemplo", "PI", null, null, null));
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        bruno = amb.s.autores().cadastrar(adm, 2026, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        praca = protocolar(pl, "Dispõe sobre a denominação da Praça Central", ana);
        iluminacao = protocolar(req, "=1+1 requer; informações \"urgentes\" sobre a iluminação", bruno, ana);
        hortas = protocolar(pl, "Institui o programa de hortas comunitárias", bruno);
        poda = protocolar(req, "Requer a poda das árvores da praça", ana);
        amb.s.materias().cancelar(adm, Ambiente.SENHA, hortas.id(), "protocolada em duplicidade");
        agora.set(Instant.parse("2027-01-10T12:00:00Z"));
        amb.s.materias().confirmarExercicio(adm, 2027); // primeiro protocolo do ano (§2)
        String ana2027 = amb.s.autores().cadastrar(adm, 2027, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        lei2027 = protocolar(pl, "Altera a lei que denominou a praça", ana2027);
    }

    Materia protocolar(String tipo, String ementa, String... autores) {
        return amb.protocolar(pasta, adm, tipo, ementa, List.of(autores));
    }

    static List<Object> coluna(Relatorio r, int c) {
        return r.linhas().stream().map(l -> l.get(c)).toList();
    }

    @Test
    void livroGeralSemCanceladasNaOrdemDoProtocolo() {
        Relatorio r = rel.montar(adm, TipoDeRelatorio.LIVRO_GERAL,
                FiltroDeMaterias.doExercicio(2026).comSituacao(SituacaoNaPesquisa.TODAS));
        assertEquals("Livro geral de protocolos", r.titulo());
        assertEquals(List.of("001/2026", "002/2026", "004/2026"), coluna(r, 0));
        assertEquals(List.of("PL 001/2026", "REQ 001/2026", "REQ 002/2026"), coluna(r, 1));
        assertEquals("Vereador Bruno Costa; Vereadora Ana Lima", r.linhas().get(1).get(4));
        assertEquals("15/12/2026 10:15", r.linhas().getFirst().get(3));
        assertEquals("PDF com selo", r.linhas().getFirst().get(6));
        assertEquals(List.of("Câmara Municipal de Exemplo", "Secretaria Legislativa", "Exemplo/PI"), r.instituicao());
        assertEquals(List.of("Exercício: 2026"), r.filtros());
        assertTrue(r.emissao().startsWith("Emitido em 10/01/2027 09:00 por "), r.emissao());
        assertEquals("Total: 3 matérias.", r.notas().getFirst());
        assertTrue(r.notas().get(1).contains("canceladas não constam"));
    }

    @Test
    void canceladas() {
        Relatorio r = rel.montar(adm, TipoDeRelatorio.CANCELADAS, FiltroDeMaterias.todas());
        assertEquals(List.of("003/2026"), coluna(r, 0));
        assertEquals("protocolada em duplicidade", r.linhas().getFirst().get(5));
    }

    @Test
    void porTipoEPorAutorComCoautoria() {
        Relatorio t = rel.montar(adm, TipoDeRelatorio.POR_TIPO, FiltroDeMaterias.doExercicio(2026));
        assertEquals(List.of(List.of("Projeto de Lei (PL)", 1), List.of("Requerimento (REQ)", 2), List.of("Total", 3)),
                t.linhas());

        Relatorio a = rel.montar(adm, TipoDeRelatorio.POR_AUTOR, FiltroDeMaterias.doExercicio(2026));
        assertEquals(List.of(List.of("Vereadora Ana Lima", 2026, 3, 2, 1), List.of("Vereador Bruno Costa", 2026, 1, 1, 0)),
                a.linhas(), "a coautoria conta para Ana; a cancelada não conta para Bruno");
        assertEquals("Total de matérias: 3 (cada matéria conta uma vez).", a.notas().getFirst());

        Relatorio todos = rel.montar(adm, TipoDeRelatorio.POR_AUTOR, FiltroDeMaterias.todas());
        assertEquals(3, todos.linhas().size(), "o autor é cadastrado por exercício");
    }

    @Test
    void producaoMensal() {
        Relatorio r = rel.montar(adm, TipoDeRelatorio.PRODUCAO_MENSAL, FiltroDeMaterias.todas());
        assertEquals(List.of("Mês", "Projeto de Lei (PL)", "Requerimento (REQ)", "Total"),
                r.colunas().stream().map(Relatorio.Coluna::titulo).toList());
        assertEquals(List.of(List.of("12/2026", 1, 2, 3), List.of("01/2027", 1, 0, 1), List.of("Total", 2, 2, 4)),
                r.linhas());
    }

    @Test
    void resultadoDaPesquisaComSituacaoEFiltrosDescritos() {
        FiltroDeMaterias f = new FiltroDeMaterias.Construtor().palavras("praça").situacao(SituacaoNaPesquisa.TODAS)
                .tipos(Set.of(pl)).autores(Set.of(ana)).montar();
        Relatorio r = rel.montar(adm, TipoDeRelatorio.RESULTADO_DA_PESQUISA, f);
        assertEquals(List.of("PL 001/2026"), coluna(r, 1));
        assertEquals("Protocolada", r.linhas().getFirst().get(8));
        assertEquals(List.of("Exercícios: todos", "Tipos: Projeto de Lei", "Autores: Vereadora Ana Lima (2026)",
                "Palavras: praça", "Situação: protocoladas e canceladas",
                "Ordem: protocolo geral, do mais recente ao mais antigo"), r.filtros());
    }

    @Test
    void exportaPdf() throws Exception {
        Path arq = rel.exportar(adm, TipoDeRelatorio.LIVRO_GERAL, FiltroDeMaterias.doExercicio(2026),
                FormatoDeRelatorio.PDF, pasta.resolve("relatorios"), ';');
        assertEquals("Livro geral de protocolos - 2027-01-10 0900.pdf", arq.getFileName().toString());
        try (PDDocument d = Loader.loadPDF(arq.toFile())) {
            String t = new PDFTextStripper().getText(d);
            assertTrue(t.contains("Câmara Municipal de Exemplo"), t);
            assertTrue(t.contains("Livro geral de protocolos"));
            assertTrue(t.contains("Página 1 de 1"));
            assertTrue(t.contains("Dispõe sobre a denominação da Praça Central"));
            assertFalse(t.contains("hortas"));
        }
        Path segundo = rel.exportar(adm, TipoDeRelatorio.LIVRO_GERAL, FiltroDeMaterias.doExercicio(2026),
                FormatoDeRelatorio.PDF, pasta.resolve("relatorios"), ';');
        assertEquals("Livro geral de protocolos - 2027-01-10 0900 (2).pdf", segundo.getFileName().toString(),
                "não sobrescreve");
    }

    @Test
    void pdfComMuitasLinhasELinhaMaiorQueAPagina() throws Exception {
        String bruno = amb.s.autores().cadastrar(adm, 2027, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        for (int i = 0; i < 40; i++) {
            protocolar(pl, "Matéria de número " + i + " " + "com texto comprido para ocupar linhas ".repeat(12), bruno);
        }
        protocolar(pl, "Inicio " + "palavra ".repeat(490) + "Fim", bruno); // cerca de 4000 caracteres
        Path arq = rel.exportar(adm, TipoDeRelatorio.LIVRO_GERAL, FiltroDeMaterias.todas(), FormatoDeRelatorio.PDF,
                pasta, ';');
        try (PDDocument d = Loader.loadPDF(arq.toFile())) {
            int paginas = d.getNumberOfPages();
            assertTrue(paginas > 3, "páginas: " + paginas);
            String t = new PDFTextStripper().getText(d);
            assertTrue(t.contains("Página " + paginas + " de " + paginas));
            assertTrue(t.contains("Inicio") && t.contains("Fim"), "a linha longa sai inteira, mesmo partida");
            assertTrue(t.contains("(continuação)"));
            assertTrue(t.contains("Total: 45 matérias."));
        }
    }

    @Test
    void exportaCsvProtegidoContraFormulas() throws Exception {
        Path arq = rel.exportar(adm, TipoDeRelatorio.LIVRO_GERAL, FiltroDeMaterias.doExercicio(2026),
                FormatoDeRelatorio.CSV, pasta, ';');
        byte[] b = Files.readAllBytes(arq);
        assertEquals(0xEF, b[0] & 0xFF, "UTF-8 com BOM");
        List<String> linhas = List.of(new String(b, StandardCharsets.UTF_8).substring(1).split("\r\n"));
        assertEquals(4, linhas.size());
        assertEquals("Protocolo geral;Identificação;Tipo;Data e hora oficial;Autoria;Ementa;Entrega;Versão",
                linhas.getFirst());
        assertTrue(linhas.get(2).contains(";\"'=1+1 requer; informações \"\"urgentes\"\" sobre a iluminação\";"),
                linhas.get(2));
        assertTrue(linhas.get(2).endsWith(";PDF com selo;1"));

        Path virgula = rel.exportar(adm, TipoDeRelatorio.POR_TIPO, FiltroDeMaterias.doExercicio(2026),
                FormatoDeRelatorio.CSV, pasta, ',');
        assertTrue(Files.readString(virgula).contains("Tipo,Matérias\r\nProjeto de Lei (PL),1\r\n"));
        assertThrows(ErroDeDominio.class, () -> rel.exportar(adm, TipoDeRelatorio.POR_TIPO, FiltroDeMaterias.todas(),
                FormatoDeRelatorio.CSV, pasta, '|'));
    }

    @Test
    void exportaXlsxComTextoQueNuncaEFormula() throws Exception {
        Path arq = rel.exportar(adm, TipoDeRelatorio.LIVRO_GERAL, FiltroDeMaterias.doExercicio(2026),
                FormatoDeRelatorio.XLSX, pasta, ';');
        try (XSSFWorkbook wb = new XSSFWorkbook(arq.toFile())) {
            org.apache.poi.xssf.usermodel.XSSFSheet sh = wb.getSheetAt(0);
            assertEquals("Livro geral de protocolos", sh.getSheetName());
            assertEquals("Câmara Municipal de Exemplo", sh.getRow(0).getCell(0).getStringCellValue());
            Row cab = null;
            for (Row r : sh) {
                if (r.getCell(0) != null && "Protocolo geral".equals(r.getCell(0).getStringCellValue())) {
                    cab = r;
                }
            }
            assertTrue(cab != null, "linha de cabeçalho");
            Row l2 = sh.getRow(cab.getRowNum() + 2);
            assertEquals(CellType.STRING, l2.getCell(5).getCellType());
            assertEquals("=1+1 requer; informações \"urgentes\" sobre a iluminação", l2.getCell(5).getStringCellValue());
            assertEquals(CellType.NUMERIC, l2.getCell(7).getCellType());
            assertTrue(sh.getCTWorksheet().isSetAutoFilter());
        }
    }

    @Test
    void permissoes() {
        Sessao leitor = amb.operador("leitor", Permissao.CONSULTAR);
        assertEquals(4, rel.montar(leitor, TipoDeRelatorio.LIVRO_GERAL, FiltroDeMaterias.todas()).linhas().size());
        assertThrows(AcessoNegado.class, () -> rel.exportar(leitor, TipoDeRelatorio.LIVRO_GERAL,
                FiltroDeMaterias.todas(), FormatoDeRelatorio.PDF, pasta, ';'));
        Sessao exportador = amb.operador("exportador", Permissao.EXPORTAR);
        assertThrows(AcessoNegado.class, () -> rel.exportar(exportador, TipoDeRelatorio.LIVRO_GERAL,
                FiltroDeMaterias.todas(), FormatoDeRelatorio.PDF, pasta, ';'), "exportar também exige consultar");
    }
}
