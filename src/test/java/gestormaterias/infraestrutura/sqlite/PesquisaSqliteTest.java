package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.OrdemDaPesquisa;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Pesquisa rápida e avançada sobre a versão vigente, com banco real (§11). */
class PesquisaSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    ServicoDePesquisa p;
    String pl, req, ana, bruno, ana2027;
    Materia praca, iluminacao, hortas, poda, lei2027;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        p = amb.s.pesquisa();
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        bruno = amb.s.autores().cadastrar(adm, 2026, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        praca = protocolar(pl, "Dispõe sobre a denominação da Praça Central", ana);
        iluminacao = protocolar(req, "Requer informações sobre a iluminação pública", bruno, ana);
        hortas = protocolar(pl, "Institui o programa de hortas comunitárias", bruno);
        agora.set(Instant.parse("2026-12-16T02:30:00Z")); // 15/12/2026 23:30 no fuso institucional
        poda = protocolar(req, "Requer a poda das árvores da praça", ana);
        amb.s.materias().cancelar(adm, Ambiente.SENHA, hortas.id(), "protocolada em duplicidade");
        agora.set(Instant.parse("2027-01-10T12:00:00Z"));
        amb.s.materias().confirmarExercicio(adm, 2027); // primeiro protocolo do ano (§2)
        ana2027 = amb.s.autores().cadastrar(adm, 2027, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        lei2027 = protocolar(pl, "Altera a lei que denominou a praça", ana2027);
    }

    Materia protocolar(String tipo, String ementa, String... autores) {
        return amb.s.materias().protocolar(adm, tipo, ementa, List.of(autores));
    }

    List<String> ids(FiltroDeMaterias f) {
        return p.pesquisar(adm, f, 1, ServicoDePesquisa.TAMANHO_MAXIMO).materias().stream().map(Materia::id).toList();
    }

    FiltroDeMaterias.Construtor filtro() {
        return new FiltroDeMaterias.Construtor();
    }

    @Test
    void palavrasSemDiferenciarAcentosEMaiusculasPeloComeco() {
        assertEquals(List.of(lei2027.id(), poda.id(), praca.id()), ids(filtro().palavras("PRACA").montar()));
        assertEquals(List.of(lei2027.id(), praca.id()), ids(filtro().palavras("denomin praça").montar()),
                "o começo basta: \"denomin\" acha \"denominação\" e \"denominou\"");
        assertEquals(List.of(praca.id()), ids(filtro().palavras("denomin praça central").montar()), "todas as palavras");
        assertEquals(List.of(iluminacao.id()), ids(filtro().palavras("iluminacao publica").montar()));
        assertEquals(List.of(), ids(filtro().palavras("hortas").montar()), "cancelada fica fora por padrão");
        assertEquals(List.of(hortas.id()),
                ids(filtro().palavras("hortas").situacao(SituacaoNaPesquisa.TODAS).montar()));
    }

    @Test
    void palavrasAlcancamAutoresTipoEIdentificacao() {
        assertEquals(List.of(poda.id(), iluminacao.id(), praca.id()), ids(filtro().palavras("ana lima").exercicio(2026).montar()));
        assertEquals(List.of(poda.id(), iluminacao.id()), ids(filtro().palavras("requerimento").montar()));
        // a identificação entra com o protocolo geral: "002" acha a REQ 002 e a matéria de geral 002
        assertEquals(List.of(poda.id(), iluminacao.id()), ids(filtro().palavras("REQ 002").montar()));
    }

    @Test
    void textoComSintaxeDaBuscaNaoQuebraAPesquisa() {
        assertEquals(List.of(), ids(filtro().palavras("praça\" OR ementa:* NEAR(x) AND -").montar()));
        assertEquals(3, ids(filtro().palavras("\"praça\"").montar()).size());
    }

    @Test
    void filtrosCombinados() {
        assertEquals(List.of(praca.id()), ids(filtro().tipos(Set.of(pl)).exercicio(2026).montar()));
        assertEquals(List.of(poda.id()), ids(filtro().autores(Set.of(ana)).tipos(Set.of(req)).geral(3, 4).montar()));
        assertEquals(List.of(poda.id(), iluminacao.id(), praca.id()), ids(filtro().autores(Set.of(ana)).montar()),
                "coautoria conta");
        assertEquals(List.of(iluminacao.id(), praca.id()), ids(filtro().geral(1, 2).exercicio(2026).montar()));
        assertEquals(List.of(lei2027.id(), praca.id()), ids(filtro().geral(1, 1).montar()), "número em todos os exercícios");
        assertEquals(List.of(poda.id()), ids(filtro().materia(2, 2).tipos(Set.of(req)).montar()));
        assertEquals(List.of(hortas.id()), ids(filtro().situacao(SituacaoNaPesquisa.CANCELADAS).montar()));
    }

    @Test
    void periodoNoFusoInstitucional() {
        LocalDate dia15 = LocalDate.of(2026, 12, 15);
        assertEquals(List.of(poda.id(), iluminacao.id(), praca.id()), ids(filtro().periodo(dia15, dia15).montar()),
                "23:30 de 15/12 no fuso institucional ainda é dia 15");
        assertEquals(List.of(), ids(filtro().periodo(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 31)).montar()));
        assertEquals(List.of(lei2027.id()), ids(filtro().periodo(LocalDate.of(2026, 12, 16), null).montar()));
    }

    @Test
    void ordensEPaginacao() {
        assertEquals(List.of(praca.id(), iluminacao.id(), poda.id(), lei2027.id()),
                ids(filtro().ordem(OrdemDaPesquisa.PROTOCOLO_GERAL).montar()));
        assertEquals(List.of(praca.id(), poda.id(), lei2027.id()),
                ids(filtro().palavras("praça").ordem(OrdemDaPesquisa.DATA_OFICIAL).montar()));
        assertEquals(List.of(praca.id(), iluminacao.id(), poda.id(), lei2027.id()),
                ids(filtro().ordem(OrdemDaPesquisa.IDENTIFICACAO).montar()));
        ServicoDePesquisa.Pagina pg = p.pesquisar(adm, filtro().ordem(OrdemDaPesquisa.PROTOCOLO_GERAL).montar(), 2, 3);
        assertEquals(4, pg.total());
        assertEquals(2, pg.paginas());
        assertEquals(List.of(lei2027.id()), pg.materias().stream().map(Materia::id).toList());
        assertThrows(ErroDeDominio.class, () -> p.pesquisar(adm, FiltroDeMaterias.todas(), 0, 10));
        assertThrows(ErroDeDominio.class, () -> p.pesquisar(adm, FiltroDeMaterias.todas(), 1, 1000));
    }

    @Test
    void pesquisaRapida() {
        assertEquals(List.of(lei2027.id(), praca.id()), ids(p.rapida(adm, "1")));
        assertEquals(List.of(praca.id()), ids(p.rapida(adm, "001/2026")));
        assertEquals(List.of(hortas.id()), ids(p.rapida(adm, "3")), "a rápida inclui canceladas");
        assertEquals(List.of(lei2027.id()), ids(p.rapida(adm, "pl 1/2027")));
        assertEquals(List.of(poda.id()), ids(p.rapida(adm, "REQ. 2")));
        assertEquals(OrdemDaPesquisa.RELEVANCIA, p.rapida(adm, "praça central").ordem());
        assertEquals(List.of(praca.id()), ids(p.rapida(adm, "praça central")));
        assertEquals("XYZ 1", p.rapida(adm, "XYZ 1").palavras(), "sigla desconhecida vira palavras");
        assertThrows(ErroDeDominio.class, () -> p.rapida(adm, "  "));
    }

    @Test
    void indiceAcompanhaCorrecaoECancelamento() {
        amb.s.materias().corrigir(adm, Ambiente.SENHA, praca.id(),
                Correcao.motivo("ementa errada").ementa("Dispõe sobre a denominação do Largo do Mercado").montar());
        assertEquals(List.of(lei2027.id(), poda.id()), ids(filtro().palavras("praça").montar()));
        assertEquals(List.of(praca.id()), ids(filtro().palavras("largo mercado").montar()));
        assertEquals(List.of(praca.id()), ids(filtro().comCorrecao(true).montar()));
        assertEquals(3, ids(filtro().comCorrecao(false).montar()).size());

        amb.s.materias().cancelar(adm, Ambiente.SENHA, poda.id(), "pedido da autora");
        assertEquals(List.of(lei2027.id()), ids(filtro().palavras("praça").montar()));
        assertEquals(List.of(lei2027.id(), poda.id()),
                ids(filtro().palavras("praça").situacao(SituacaoNaPesquisa.TODAS).montar()));
    }

    @Test
    void filtroDeAssinatura() {
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.assinado(pasta.resolve("a.pdf"), "assinado", 2)).rascunho();
        amb.s.rascunhos().salvar(adm, r.id(), req, "Requer documento assinado", List.of(ana2027));
        Materia assinada = amb.s.materias().protocolar(adm, r.id());
        assertEquals(List.of(assinada.id()), ids(filtro().comAssinatura(true).montar()));
        assertEquals(4, ids(filtro().comAssinatura(false).montar()).size(), "sem PDF conta como sem assinatura");
    }

    @Test
    void exigePermissaoDeConsultar() {
        Sessao sem = amb.operador("protocolador", Permissao.PROTOCOLAR);
        assertThrows(AcessoNegado.class, () -> p.pesquisar(sem, FiltroDeMaterias.todas(), 1, 10));
        Sessao com = amb.operador("leitor", Permissao.CONSULTAR);
        assertEquals(4, p.pesquisar(com, FiltroDeMaterias.todas(), 1, 10).total());
    }
}
