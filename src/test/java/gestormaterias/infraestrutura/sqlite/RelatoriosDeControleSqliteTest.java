package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.relatorios.FiltroDoRelatorioDeAuditoria;
import gestormaterias.aplicacao.relatorios.FormatoDeRelatorio;
import gestormaterias.aplicacao.relatorios.Periodo;
import gestormaterias.aplicacao.relatorios.Relatorio;
import gestormaterias.aplicacao.relatorios.ServicoDeRelatorios;
import gestormaterias.aplicacao.relatorios.TipoDeRelatorio;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Relatórios de controle: correções, números escolhidos manualmente, auditoria e quem protocolou (§11, §7). */
class RelatoriosDeControleSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-01T13:00:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    Sessao operador;
    ServicoDeRelatorios rel;
    String pl, ana;
    Materia praca, hortas, poda, doOperador;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        rel = amb.s.relatorios();
        operador = amb.operador("operadora", Permissao.PROTOCOLAR, Permissao.CONSULTAR, Permissao.CORRIGIR,
                Permissao.REUTILIZAR_NUMEROS, Permissao.EXPORTAR);
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        praca = amb.s.materias().protocolar(adm, pl, "Denomina a Praça Central", List.of(ana));      // 001
        hortas = amb.s.materias().protocolar(adm, pl, "Institui hortas comunitárias", List.of(ana)); // 002
        poda = amb.s.materias().protocolar(adm, pl, "Dispõe sobre a poda", List.of(ana));            // 003
        doOperador = amb.s.materias().protocolar(operador, pl, "Cria o conselho da juventude", List.of(ana)); // 004

        agora.set(Instant.parse("2026-12-05T14:00:00Z"));
        amb.s.materias().cancelar(adm, Ambiente.SENHA, hortas.id(), "protocolada em duplicidade");
        agora.set(Instant.parse("2026-12-10T15:00:00Z"));
        amb.s.materias().corrigir(adm, Ambiente.SENHA, praca.id(),
                Correcao.motivo("erro de digitação").ementa("Denomina a Praça Central de Exemplo").montar());
        agora.set(Instant.parse("2026-12-12T16:00:00Z"));
        amb.s.materias().corrigir(operador, Ambiente.SENHA, poda.id(),
                Correcao.motivo("reutilização autorizada pela Mesa").numeroGeral(2).montar());
    }

    static List<Object> coluna(Relatorio r, int c) {
        return r.linhas().stream().map(l -> l.get(c)).toList();
    }

    @Test
    void correcoesComQuemCorrigiuEPeriodo() {
        FiltroDeMaterias todas = FiltroDeMaterias.todas().comSituacao(SituacaoNaPesquisa.TODAS);
        Relatorio r = rel.montar(adm, TipoDeRelatorio.CORRECOES, todas);
        assertEquals("Correções de matérias", r.titulo());
        assertEquals(2, r.linhas().size());
        assertEquals(List.of("10/12/2026 12:00", "001/2026", "PL 001/2026", 2, "ementa", "erro de digitação",
                "Administradora (admin)", "Protocolada"), r.linhas().getFirst());
        assertEquals(List.of("12/12/2026 13:00", "002/2026", "PL 003/2026", 2, "número geral",
                "reutilização autorizada pela Mesa", "Operador operadora (operadora)", "Protocolada"), r.linhas().get(1));
        assertEquals("Total: 2 correções em 2 matérias.", r.notas().getFirst());

        Relatorio periodo = rel.montar(adm, TipoDeRelatorio.CORRECOES, todas,
                new Periodo(LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 31)));
        assertEquals(List.of("PL 003/2026"), coluna(periodo, 2));
        assertTrue(periodo.filtros().contains("Período (data da correção): 11/12/2026 a 31/12/2026"), periodo.filtros().toString());
        assertThrows(ErroDeDominio.class, () -> new Periodo(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)));
    }

    @Test
    void numerosEscolhidosManualmente() {
        Relatorio r = rel.montar(adm, TipoDeRelatorio.REUTILIZACOES, FiltroDeMaterias.doExercicio(2026));
        assertEquals("Números escolhidos manualmente", r.titulo());
        assertEquals(1, r.linhas().size(), "o número automático não conta");
        assertEquals(List.of("12/12/2026 13:00", "Protocolo geral", "002/2026", "PL 003/2026 (geral 002/2026)",
                "Sim (1 vez)", "reutilização autorizada pela Mesa", "Operador operadora (operadora)", "Em uso"),
                r.linhas().getFirst());
        assertEquals(List.of("Exercício: 2026"), r.filtros());

        assertEquals(0, rel.montar(adm, TipoDeRelatorio.REUTILIZACOES, FiltroDeMaterias.todas(),
                new Periodo(null, LocalDate.of(2026, 12, 11))).linhas().size());
        assertEquals(0, rel.montar(adm, TipoDeRelatorio.REUTILIZACOES, FiltroDeMaterias.doExercicio(2027))
                .linhas().size());

        // O número 003, liberado pela correção, volta para outra matéria: aparece como usado antes.
        agora.set(Instant.parse("2026-12-14T16:00:00Z"));
        amb.s.materias().corrigir(adm, Ambiente.SENHA, doOperador.id(),
                Correcao.motivo("ordem cronológica").numeroGeral(3).montar());
        Relatorio depois = rel.montar(adm, TipoDeRelatorio.REUTILIZACOES, FiltroDeMaterias.todas());
        assertEquals(List.of("002/2026", "003/2026"), coluna(depois, 2));
        assertEquals("Sim (1 vez)", depois.linhas().get(1).get(4));
        assertEquals("Administradora (admin)", depois.linhas().get(1).get(6));
    }

    @Test
    void filtroPorQuemProtocolou() {
        String idOperador = amb.s.identidade().listar(adm).stream().filter(u -> u.login().equals("operadora"))
                .findFirst().orElseThrow().id();
        FiltroDeMaterias f = new FiltroDeMaterias.Construtor().protocoladoPor(Set.of(idOperador)).montar();
        Relatorio r = rel.montar(adm, TipoDeRelatorio.LIVRO_GERAL, f);
        assertEquals(List.of("PL 004/2026"), coluna(r, 1));
        assertTrue(r.filtros().contains("Protocoladas por: Operador operadora (operadora)"), r.filtros().toString());
        assertEquals(1, amb.s.pesquisa().pesquisar(adm, f, 1, 20).total());
    }

    @Test
    void auditoriaPorPeriodoUsuarioEAcao() throws Exception {
        Relatorio tudo = rel.montarAuditoria(adm, new FiltroDoRelatorioDeAuditoria(null, null, null));
        assertTrue(tudo.linhas().size() > 10);
        assertEquals("configuração inicial", tudo.linhas().getFirst().get(2), "ordem cronológica");
        List<Object> tipo = tudo.linhas().stream().filter(l -> l.get(2).equals("tipo de matéria cadastrado")).findFirst()
                .orElseThrow();
        assertEquals("tipo Projeto de Lei", tipo.get(3));
        assertEquals("nome: Projeto de Lei | sigla: PL | descrição: - | compara com as leis do acervo: sim", tipo.get(4),
                "campo vazio aparece como -");

        Relatorio cancel = rel.montarAuditoria(adm, new FiltroDoRelatorioDeAuditoria(
                new Periodo(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5)), null, Set.of(AcaoAuditada.MATERIA_CANCELADA)));
        assertEquals(1, cancel.linhas().size());
        assertEquals(List.of("05/12/2026 11:00:00", "admin", "matéria cancelada", "PL 002/2026",
                "identificação: PL 002/2026 | protocolo geral: 002/2026", "protocolada em duplicidade"),
                cancel.linhas().getFirst());
        assertEquals(List.of("Período (data do registro): 05/12/2026", "Ações: matéria cancelada"), cancel.filtros());

        String idOperador = amb.s.identidade().listar(adm).stream().filter(u -> u.login().equals("operadora"))
                .findFirst().orElseThrow().id();
        Relatorio doOp = rel.montarAuditoria(adm, new FiltroDoRelatorioDeAuditoria(
                Periodo.todo(), idOperador, Set.of(AcaoAuditada.MATERIA_CORRIGIDA)));
        assertEquals(1, doOp.linhas().size());
        assertTrue(doOp.linhas().getFirst().get(4).toString().contains("número geral: 003/2026 → 002/2026"),
                doOp.linhas().getFirst().get(4).toString());

        assertThrows(AcessoNegado.class, () -> rel.montarAuditoria(operador,
                new FiltroDoRelatorioDeAuditoria(null, null, null)), "só administrador e suporte");
        assertThrows(IllegalArgumentException.class, () -> rel.montar(adm, TipoDeRelatorio.AUDITORIA,
                FiltroDeMaterias.todas()));

        Path csv = rel.exportarAuditoria(adm, new FiltroDoRelatorioDeAuditoria(null, null,
                Set.of(AcaoAuditada.MATERIA_CANCELADA)), FormatoDeRelatorio.CSV, pasta, ';');
        assertTrue(csv.getFileName().toString().startsWith("Registro de auditoria - "));
        String texto = Files.readString(csv, StandardCharsets.UTF_8);
        assertTrue(texto.contains("Data e hora;Usuário;Ação;Registro;Alterações;Motivo"), texto);
        assertTrue(texto.contains("protocolada em duplicidade"));
        Path pdf = rel.exportar(adm, TipoDeRelatorio.CORRECOES, FiltroDeMaterias.todas(), FormatoDeRelatorio.PDF,
                pasta, ';');
        assertTrue(Files.size(pdf) > 0);
    }
}
