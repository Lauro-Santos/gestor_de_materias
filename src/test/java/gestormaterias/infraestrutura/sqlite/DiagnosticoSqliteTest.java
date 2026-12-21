package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico.Diagnostico;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico.Gravidade;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico.Item;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.acervo.DadosDaLei;
import gestormaterias.dominio.acervo.SituacaoDaLei;
import gestormaterias.dominio.acervo.TipoNormativo;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Diagnóstico técnico do suporte (§7 RF091, §12). */
class DiagnosticoSqliteTest {
    static final String EMENTA = "Denomina Rua das Orquídeas Azuis a via projetada do loteamento Bela Vista.";

    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao suporte;
    String pl;
    String ana;

    @BeforeEach
    void abrir() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get);
        suporte = amb.suporte;
        pl = amb.s.tipos().cadastrar(amb.adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(amb.adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    Materia protocolar(String nome) {
        Rascunho r = amb.s.rascunhos().importar(amb.adm, Pdfs.criar(pasta.resolve(nome), 2, nome)).rascunho();
        amb.s.rascunhos().salvar(amb.adm, r.id(), pl, nome.equals("b.pdf")
                ? "Institui a semana municipal de prevenção de enchentes nas escolas." : EMENTA, List.of(ana));
        return amb.s.materias().protocolar(amb.adm, r.id());
    }

    static Optional<Item> item(Diagnostico d, String area, String titulo) {
        return d.itens().stream().filter(i -> i.area().equals(area) && i.titulo().equals(titulo)).findFirst();
    }

    static List<Item> problemas(Diagnostico d) {
        return d.itens().stream().filter(i -> i.gravidade() == Gravidade.PROBLEMA).toList();
    }

    @Test
    @DisplayName("só o suporte faz o diagnóstico")
    void soSuporte() {
        assertThrows(AcessoNegado.class, () -> amb.s.diagnostico().executar(amb.adm, false, null));
        Sessao op = amb.operador("operador1", Permissao.values());
        assertThrows(AcessoNegado.class, () -> amb.s.diagnostico().executar(op, false, null));
    }

    @Test
    @DisplayName("ambiente em ordem: nenhum problema, todas as áreas, auditoria, relatório sem dados pessoais")
    void emOrdem() throws Exception {
        protocolar("a.pdf");
        amb.s.acervo().cadastrar(amb.adm, new DadosDaLei("Município de Teste (SP)", TipoNormativo.LEI_ORDINARIA, 1,
                2020, "Dispõe sobre a coleta seletiva.", null, SituacaoDaLei.VIGENTE, null, null), null);
        amb.operador("protocolista", Permissao.PROTOCOLAR);
        Diagnostico d = amb.s.diagnostico().executar(suporte, true, null);
        assertEquals(List.of(), problemas(d), "ambiente novo e em ordem");
        assertEquals(List.of("Computador", "Banco de dados", "PDFs guardados", "Relógio e exercício", "Câmara",
                "Contas", "Backup", "Pasta externa", "Texto dos PDFs", "Logs técnicos"),
                d.itens().stream().map(Item::area).distinct().toList());
        assertEquals(Gravidade.OK, item(d, "Banco de dados", "estrutura").orElseThrow().gravidade());
        assertEquals(Gravidade.OK, item(d, "Banco de dados", "índices de pesquisa").orElseThrow().gravidade());
        assertEquals(Gravidade.OK, item(d, "PDFs guardados", "conteúdo (SHA-256)").orElseThrow().gravidade());
        assertTrue(item(d, "Banco de dados", "registros").orElseThrow().detalhe()
                .startsWith("1 matérias protocoladas, 0 canceladas, 0 rascunhos abertos, 1 leis no acervo"));
        assertEquals(Gravidade.AVISO, item(d, "Contas", "códigos de recuperação").orElseThrow().gravidade());
        assertEquals("sem código vigente: suporte e Câmara (menu de usuários, opção k)",
                item(d, "Contas", "códigos de recuperação").orElseThrow().detalhe());
        assertTrue(d.itens().stream().anyMatch(i -> i.area().equals("Backup") && i.gravidade() == Gravidade.AVISO),
                "sem pasta de backup: aviso");

        String texto = amb.s.diagnostico().texto(d);
        for (String pessoal : List.of("Orquídeas", "protocolista", "Ana Lima", "coleta seletiva", "Câmara Municipal")) {
            assertFalse(texto.contains(pessoal), "o relatório não traz: " + pessoal);
        }
        Path arquivo = amb.s.diagnostico().gravar(suporte, d);
        assertEquals(pasta.resolve("diagnosticos"), arquivo.getParent());
        assertEquals(texto, Files.readString(arquivo));
        assertTrue(amb.s.diagnostico().gravar(suporte, d).getFileName().toString().endsWith("(2).txt"),
                "não sobrescreve");

        EventoDeAuditoria ev = amb.s.auditoria().listar(amb.adm, FiltroDeAuditoria.recentes(5)).stream()
                .filter(e -> e.acao() == AcaoAuditada.DIAGNOSTICO_EXECUTADO).findFirst().orElseThrow();
        assertEquals("completo", ev.depois().get("modo"));
        assertEquals(d.resumo(), ev.depois().get("resultado"));
    }

    @Test
    @DisplayName("PDF apagado ou alterado fora do sistema; arquivos sem registro")
    void guardaDosPdfs() throws Exception {
        protocolar("a.pdf");
        protocolar("b.pdf");
        List<Materia> ms = amb.s.materias().listar(amb.adm, 2026);
        String apagado = ms.get(0).vigente().documentoOriginal();
        String alterado = ms.get(1).vigente().documentoOriginal();
        Path p1 = amb.armazem.caminho(apagado);
        p1.toFile().setWritable(true);
        Files.delete(p1);
        Path p2 = amb.armazem.caminho(alterado);
        p2.toFile().setWritable(true);
        byte[] bytes = Files.readAllBytes(p2);
        bytes[bytes.length / 2] ^= 1; // mesmo tamanho, outro conteúdo
        Files.write(p2, bytes);
        Path sobra = pasta.resolve("documentos").resolve("ab").resolve("ab".repeat(32) + ".pdf");
        Files.createDirectories(sobra.getParent());
        Files.writeString(sobra, "sobra");

        Diagnostico rapido = amb.s.diagnostico().executar(suporte, false, null);
        Item ausentes = item(rapido, "PDFs guardados", "PDFs ausentes").orElseThrow();
        assertEquals(Gravidade.PROBLEMA, ausentes.gravidade());
        assertTrue(ausentes.detalhe().contains(apagado.substring(0, 12)), ausentes.detalhe());
        assertTrue(item(rapido, "PDFs guardados", "PDFs alterados fora do sistema").isEmpty(),
                "o rápido só confere o tamanho");
        assertTrue(item(rapido, "PDFs guardados", "PDFs sem registro").orElseThrow().detalhe().startsWith("1 "));

        int[] visto = {0};
        Diagnostico completo = amb.s.diagnostico().executar(suporte, true, n -> visto[0] = n);
        Item alt = item(completo, "PDFs guardados", "PDFs alterados fora do sistema").orElseThrow();
        assertEquals(Gravidade.PROBLEMA, alt.gravidade());
        assertTrue(alt.detalhe().contains(alterado.substring(0, 12)), alt.detalhe());
        assertTrue(visto[0] > 0, "progresso informado");
        assertEquals("2 problemas" , completo.resumo().split(",")[0]);
    }

    @Test
    @DisplayName("índice de pesquisa inconsistente e relógio atrasado viram problema")
    void indiceERelogio() throws Exception {
        protocolar("a.pdf");
        try (Connection c = amb.banco.conectar(); Statement st = c.createStatement()) {
            st.execute("UPDATE pesquisa_materias_content SET c4 = 'texto que o índice não conhece'");
        }
        agora.set(Instant.parse("2026-12-10T10:00:00Z"));
        Diagnostico d = amb.s.diagnostico().executar(suporte, false, null);
        Item indices = item(d, "Banco de dados", "índices de pesquisa").orElseThrow();
        assertEquals(Gravidade.PROBLEMA, indices.gravidade());
        assertTrue(indices.detalhe().contains("pesquisa_materias"), indices.detalhe());
        assertEquals(Gravidade.PROBLEMA, item(d, "Relógio e exercício", "relógio do computador").orElseThrow()
                .gravidade());
    }
}
