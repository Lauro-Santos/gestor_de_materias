package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Selo padrão por tipo e exclusão de cadastros nunca usados (APROVADOS em 2026-12-21). */
class SeloPorTipoEExclusaoSqliteTest {
    static final ConfiguracaoDoSelo DO_PL =
            ConfiguracaoDoSelo.PADRAO.comModelo(ModeloDeSelo.MINIMALISTA).comPadrao(new PosicaoDoSelo(9, 0, 80));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String req;
    String ana;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), () -> Instant.parse("2026-12-15T13:15:00Z"));
        adm = amb.adm;
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    Rascunho importar(String nome) {
        return amb.s.rascunhos().importar(adm, Pdfs.criar(pasta.resolve(nome + ".pdf"), 3, nome)).rascunho();
    }

    Rascunho salvar(Rascunho r, String tipo) {
        return amb.s.rascunhos().salvar(adm, r.id(), tipo, "Dispõe sobre a praça " + r.nomeArquivo(), List.of(ana));
    }

    List<EventoDeAuditoria> eventos(ObjetoAuditado objeto, String id) {
        return amb.s.auditoria().listar(amb.suporte, FiltroDeAuditoria.doRegistro(objeto, id));
    }

    @Test
    @DisplayName("o rascunho começa com o selo padrão do tipo; ajuste feito pela pessoa é mantido")
    void seloPadraoDoTipo() {
        amb.s.tipos().definirSeloPadrao(adm, pl, DO_PL);
        assertEquals(DO_PL, amb.s.tipos().seloPadrao(adm, pl));
        assertEquals(ConfiguracaoDoSelo.PADRAO, amb.s.tipos().seloPadrao(adm, req), "sem padrão próprio: o geral");

        Rascunho r = importar("Praca");
        assertEquals(ConfiguracaoDoSelo.PADRAO, r.selo(), "antes de escolher o tipo: o geral");
        assertEquals(DO_PL, salvar(r, pl).selo());
        assertEquals(DO_PL, salvar(r, pl).selo(), "salvar de novo não muda");
        assertEquals(ConfiguracaoDoSelo.PADRAO, salvar(r, req).selo(), "trocou o tipo, selo não ajustado: o do novo");
        assertEquals(DO_PL, salvar(r, pl).selo());

        // A pessoa ajusta o selo: trocar o tipo não desfaz o ajuste.
        ConfiguracaoDoSelo ajustado = DO_PL.comAjuste(2, new PosicaoDoSelo(1, 90, 100));
        amb.s.rascunhos().definirSelo(adm, r.id(), ajustado);
        assertEquals(ajustado, salvar(r, req).selo());

        // O protocolo leva o selo do rascunho; mudar o padrão depois não altera a matéria.
        Rascunho outro = salvar(importar("Escola"), pl);
        Materia m = amb.s.materias().protocolar(adm, outro.id());
        amb.s.tipos().definirSeloPadrao(adm, pl, null);
        assertEquals(DO_PL, amb.s.materias().buscar(adm, m.id()).orElseThrow().vigente().selo());
        assertEquals(ConfiguracaoDoSelo.PADRAO, amb.s.tipos().seloPadrao(adm, pl), "voltou ao geral");
    }

    @Test
    @DisplayName("selo padrão: sem ajustes por página, com permissão de cadastros, na auditoria")
    void definirSeloPadrao() {
        assertThrows(ErroDeDominio.class,
                () -> amb.s.tipos().definirSeloPadrao(adm, pl, DO_PL.comAjuste(2, new PosicaoDoSelo(1, 0, 100))));
        Sessao op = amb.operador("protocolista", Permissao.PROTOCOLAR);
        assertThrows(AcessoNegado.class, () -> amb.s.tipos().definirSeloPadrao(op, pl, DO_PL));

        amb.s.tipos().definirSeloPadrao(adm, pl, DO_PL);
        EventoDeAuditoria ev = eventos(ObjetoAuditado.TIPO_DE_MATERIA, pl).getFirst();
        assertEquals(AcaoAuditada.TIPO_ALTERADO, ev.acao());
        assertEquals(ConfiguracaoDoSelo.PADRAO.descricao(), ev.antes().get("selo padrão"));
        assertEquals(DO_PL.descricao(), ev.depois().get("selo padrão"));
        int antes = eventos(ObjetoAuditado.TIPO_DE_MATERIA, pl).size();
        amb.s.tipos().definirSeloPadrao(adm, pl, DO_PL); // igual: nada muda, sem auditoria
        assertEquals(antes, eventos(ObjetoAuditado.TIPO_DE_MATERIA, pl).size());
    }

    @Test
    @DisplayName("tipo nunca usado pode ser excluído por gestor; usado, só desativado")
    void excluirTipo() {
        String engano = amb.s.tipos().cadastrar(adm, "Projeto de Lei Errado", "PLE", null).id();
        Sessao cadastrador = amb.operador("cad", Permissao.GERIR_CADASTROS);
        assertThrows(AcessoNegado.class, () -> amb.s.tipos().excluir(cadastrador, engano));
        amb.s.tipos().excluir(adm, engano);
        assertTrue(amb.s.tipos().listar(adm, true).stream().noneMatch(t -> t.id().equals(engano)));
        EventoDeAuditoria ev = eventos(ObjetoAuditado.TIPO_DE_MATERIA, engano).getFirst();
        assertEquals(AcaoAuditada.TIPO_EXCLUIDO, ev.acao());
        assertEquals("Projeto de Lei Errado", ev.antes().get("nome"));
        assertEquals("PLE", ev.antes().get("sigla"));
        // o nome e a sigla ficam livres de novo
        amb.s.tipos().cadastrar(adm, "Projeto de Lei Errado", "PLE", null);

        // Usado em rascunho, mesmo descartado: não exclui.
        Rascunho r = salvar(importar("Descartado"), req);
        amb.s.rascunhos().descartar(adm, r.id());
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> amb.s.tipos().excluir(adm, req));
        assertTrue(e.getMessage().contains("desative-o"), e.getMessage());
        // Usado em matéria: não exclui.
        amb.s.materias().protocolar(adm, pl, "Dispõe sobre a praça", List.of(ana));
        assertThrows(ErroDeDominio.class, () -> amb.s.tipos().excluir(adm, pl));
    }

    @Test
    @DisplayName("autor nunca usado pode ser excluído por gestor; usado ou copiado, só desativado")
    void excluirAutor() {
        String engano = amb.s.autores().cadastrar(adm, 2026, "Vereador Errado", NaturezaAutor.PESSOA).id();
        Sessao cadastrador = amb.operador("cad", Permissao.GERIR_CADASTROS);
        assertThrows(AcessoNegado.class, () -> amb.s.autores().excluir(cadastrador, engano));
        amb.s.autores().excluir(amb.suporte, engano);
        assertEquals(List.of(ana), amb.s.autores().listar(adm, 2026, true).stream().map(a -> a.id()).toList());
        EventoDeAuditoria ev = eventos(ObjetoAuditado.AUTOR, engano).getFirst();
        assertEquals(AcaoAuditada.AUTOR_EXCLUIDO, ev.acao());
        assertEquals("Vereador Errado", ev.antes().get("nome"));
        assertEquals("suporte", ev.usuarioLogin());

        // No rascunho (mesmo sem protocolar): usado.
        salvar(importar("Praca"), pl);
        assertThrows(ErroDeDominio.class, () -> amb.s.autores().excluir(adm, ana));
        // Copiado para outro exercício: o original é usado; a cópia nunca usada pode ser excluída.
        String beto = amb.s.autores().cadastrar(adm, 2026, "Vereador Beto", NaturezaAutor.PESSOA).id();
        String beto27 = amb.s.autores().copiar(adm, List.of(beto), 2027).getFirst().id();
        assertThrows(ErroDeDominio.class, () -> amb.s.autores().excluir(adm, beto));
        amb.s.autores().excluir(adm, beto27);
        assertEquals(Optional.empty(), amb.s.autores().listar(adm, 2027, true).stream().findFirst());
        amb.s.autores().excluir(adm, beto); // a cópia sumiu: o original voltou a ser nunca usado
    }
}
