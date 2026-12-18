package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.portas.ModeloDeVetores;
import gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca.Analise;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.semelhanca.Semelhanca;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Alerta de ementas semelhantes (§8, AC05): análise, protocolo, correção, sensibilidade e IA local. */
class SemelhancaSqliteTest {
    static final String CAMERAS = "Dispõe sobre a instalação de câmeras de videomonitoramento nas escolas municipais.";
    static final String CAMERAS_DE_NOVO = "Dispõe sobre a instalaçao de cameras de videomonitoramento nas escolas municipais e dá outras providências.";
    static final String FOGOS = "Dispõe sobre a proibição de fogos de artifício com estampido.";
    static final String CIDADAO = "Concede título de cidadão honorário ao senhor João Batista.";

    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String ana;

    @BeforeEach
    void preparar() {
        abrir(null);
    }

    void abrir(ModeloDeVetores modelo) {
        amb = Ambiente.abrir(pasta.resolve("dados").resolve("protocolo.db"), agora::get, modelo);
        adm = amb.adm;
        if (pl == null) {
            pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
            ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        }
    }

    Materia direto(String ementa) {
        return amb.s.materias().protocolar(adm, pl, ementa, List.of(ana));
    }

    String rascunho(String ementa) {
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.criar(pasta.resolve("r" + System.nanoTime() + ".pdf"), 1,
                "pdf " + System.nanoTime())).rascunho();
        amb.s.rascunhos().salvar(adm, r.id(), pl, ementa, List.of(ana));
        return r.id();
    }

    int maiorNumeroGeral() {
        return amb.s.numeracao().consultar(adm, Escopo.geral(2026)).maiorAtribuido();
    }

    static Set<String> ids(List<Semelhanca> s) {
        return s.stream().map(Semelhanca::materiaId).collect(Collectors.toSet());
    }

    @Test
    void apontaAsSemelhantesDoExercicioDaMaisParecidaParaAMenos() {
        Materia cameras = direto(CAMERAS);
        direto(FOGOS);
        direto(CIDADAO);
        Analise a = amb.s.semelhanca().analisar(adm, CAMERAS_DE_NOVO, null);
        assertEquals(3, a.comparadas());
        assertEquals(ServicoDeSemelhanca.LIMIAR_PADRAO, a.limiar());
        assertEquals(List.of("por palavras"), a.metodos());
        assertEquals(1, a.semelhancas().size());
        Semelhanca s = a.semelhancas().getFirst();
        assertEquals(cameras.id(), s.materiaId());
        assertEquals("PL 001/2026", s.identificacao());
        assertEquals(100, s.nota(), "a mesma ementa, sem acentos e com a fórmula final");
        assertEquals(Map.of("por palavras", 100), s.notasPorMetodo());
        assertTrue(s.emComum().containsAll(List.of("videomonitoramento", "cameras", "escolas")), s.emComum().toString());
        assertTrue(amb.s.semelhanca().analisar(adm, "Denomina a Rua Projetada 12.", null).semelhancas().isEmpty());
    }

    @Test
    void canceladasOutrosExerciciosEAPropriaMateriaNaoEntram() {
        Materia a = direto(CAMERAS);
        amb.s.materias().cancelar(adm, Ambiente.SENHA, a.id(), "protocolada por engano");
        assertTrue(amb.s.semelhanca().analisar(adm, CAMERAS, null).semelhancas().isEmpty(), "cancelada não entra");
        Materia b = direto(CAMERAS_DE_NOVO);
        assertTrue(amb.s.semelhanca().analisar(adm, CAMERAS, b.id()).semelhancas().isEmpty(), "a própria matéria");
        agora.set(Instant.parse("2027-01-10T13:00:00Z"));
        assertTrue(amb.s.semelhanca().analisar(adm, CAMERAS, null).semelhancas().isEmpty(), "outro exercício");
        assertEquals(0, amb.s.semelhanca().analisar(adm, CAMERAS, null).comparadas());
    }

    @Test
    void protocoloParaNoAlertaSemReservarNumeroESegueComAConfirmacao() {
        Materia cameras = direto(CAMERAS);
        String r = rascunho(CAMERAS_DE_NOVO);
        int antes = maiorNumeroGeral();
        SemelhancasAConfirmar e = assertThrows(SemelhancasAConfirmar.class, () -> amb.s.materias().protocolar(adm, r));
        assertEquals(Set.of(cameras.id()), ids(e.semelhancas()));
        assertEquals(antes, maiorNumeroGeral(), "nenhum número reservado nem consumido");
        assertThrows(SemelhancasAConfirmar.class, () -> amb.s.materias().protocolar(adm, r, Set.of("outra")));

        Materia m = amb.s.materias().protocolar(adm, r, Set.of(cameras.id()));
        assertEquals("PL 002/2026", m.vigente().identificacao());
        EventoDeAuditoria ev = amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(20)).stream()
                .filter(x -> x.acao() == AcaoAuditada.MATERIA_PROTOCOLADA && x.objetoId().equals(m.id())).findFirst()
                .orElseThrow();
        assertEquals("PL 001/2026 (100)", ev.depois().get("ementas semelhantes conferidas"));
    }

    @Test
    void pdfRepetidoBloqueiaAntesDoAlerta() {
        Path pdf = Pdfs.criar(pasta.resolve("mesmo.pdf"), 1, "mesmo");
        Sessao op = amb.operador("operador", Permissao.PROTOCOLAR);
        Rascunho r1 = amb.s.rascunhos().importar(adm, pdf).rascunho();
        Rascunho r2 = amb.s.rascunhos().importar(op, pdf).rascunho(); // rascunhos de duas pessoas
        amb.s.rascunhos().salvar(adm, r1.id(), pl, CAMERAS, List.of(ana));
        amb.s.rascunhos().salvar(op, r2.id(), pl, CAMERAS, List.of(ana));
        amb.s.materias().protocolar(adm, r1.id());
        assertThrows(gestormaterias.dominio.documentos.DocumentoDuplicado.class,
                () -> amb.s.materias().protocolar(op, r2.id()));
    }

    @Test
    void correcaoDaEmentaTambemAlerta() {
        Materia cameras = direto(CAMERAS);
        Materia fogos = direto(FOGOS);
        Correcao parecida = Correcao.motivo("ementa digitada errada").ementa(CAMERAS_DE_NOVO).montar();
        SemelhancasAConfirmar e = assertThrows(SemelhancasAConfirmar.class,
                () -> amb.s.materias().corrigir(adm, Ambiente.SENHA, fogos.id(), parecida));
        assertEquals(Set.of(cameras.id()), ids(e.semelhancas()));
        assertEquals(1, amb.s.materias().buscar(adm, fogos.id()).orElseThrow().versoes().size(), "nada mudou");

        amb.s.materias().corrigir(adm, Ambiente.SENHA, fogos.id(), Correcao.motivo("ementa digitada errada")
                .ementa(CAMERAS_DE_NOVO).semelhancasConfirmadas(Set.of(cameras.id())).montar());
        EventoDeAuditoria ev = amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(20)).stream()
                .filter(x -> x.acao() == AcaoAuditada.MATERIA_CORRIGIDA).findFirst().orElseThrow();
        assertEquals("PL 001/2026 (100)", ev.depois().get("ementas semelhantes conferidas"));

        // corrigir outro campo, sem mudar a ementa, não reabre o alerta
        String bruno = amb.s.autores().cadastrar(adm, 2026, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        amb.s.materias().corrigir(adm, Ambiente.SENHA, fogos.id(),
                Correcao.motivo("autoria").autores(List.of(ana, bruno)).ementa(CAMERAS_DE_NOVO).montar());
    }

    @Test
    void sensibilidadeConfiguravelPeloGestor() {
        direto(CAMERAS);
        String parecida = "Dispõe sobre a instalação de câmeras de segurança nas escolas da rede municipal de ensino.";
        assertTrue(amb.s.semelhanca().analisar(adm, parecida, null).semelhancas().isEmpty(), "abaixo de 75");
        Sessao op = amb.operador("operador", Permissao.PROTOCOLAR);
        assertThrows(AcessoNegado.class, () -> amb.s.semelhanca().configurarLimiar(op, 50));
        assertThrows(ErroDeDominio.class, () -> amb.s.semelhanca().configurarLimiar(adm, 29));
        assertThrows(ErroDeDominio.class, () -> amb.s.semelhanca().configurarLimiar(adm, 101));
        assertThrows(ErroDeDominio.class, () -> amb.s.semelhanca().configurarLimiar(adm, 75), "nada mudou");
        amb.s.semelhanca().configurarLimiar(adm, 50);
        assertEquals(50, amb.s.semelhanca().limiar(op));
        List<Semelhanca> s = amb.s.semelhanca().analisar(op, parecida, null).semelhancas();
        assertEquals(1, s.size());
        assertTrue(s.getFirst().nota() >= 50 && s.getFirst().nota() < 75, "nota " + s.getFirst().nota());
        EventoDeAuditoria ev = amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(5)).getFirst();
        assertEquals(AcaoAuditada.LIMIAR_DE_SEMELHANCA_CONFIGURADO, ev.acao());
        assertEquals("75", ev.antes().get("nota mínima"));
        assertEquals("50", ev.depois().get("nota mínima"));
    }

    @Test
    void quemNaoProtocolaNemCorrigeNemConsultaNaoAnalisa() {
        Sessao cadastros = amb.operador("cad", Permissao.GERIR_CADASTROS);
        assertThrows(AcessoNegado.class, () -> amb.s.semelhanca().analisar(cadastros, CAMERAS, null));
        amb.s.semelhanca().analisar(amb.operador("leitor", Permissao.CONSULTAR), CAMERAS, null);
    }

    /**
     * Modelo de IA falso: cada dimensão é um assunto, e o vetor conta as palavras do assunto. Basta
     * para provar que um modelo de verdade entra junto da comparação por palavras.
     */
    static final class ModeloFalso implements ModeloDeVetores {
        static final List<List<String>> ASSUNTOS = List.of(
                List.of("câmeras", "videomonitoramento", "monitoramento", "vídeo", "vigilância"),
                List.of("escolas", "escolares", "ensino", "alunos"),
                List.of("fogos", "estampido", "artifício", "barulho"));
        final List<String> textos = new ArrayList<>();

        @Override
        public String id() {
            return "falso@1";
        }

        @Override
        public float[] vetor(String texto) {
            textos.add(texto);
            float[] v = new float[ASSUNTOS.size() + 1];
            v[ASSUNTOS.size()] = 0.01f; // nunca nulo
            for (String p : texto.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}]+")) {
                for (int i = 0; i < ASSUNTOS.size(); i++) {
                    if (ASSUNTOS.get(i).contains(p)) {
                        v[i]++;
                    }
                }
            }
            return v;
        }
    }

    @Test
    void modeloDeIaLocalEntraJuntoComAComparacaoPorPalavras() throws Exception {
        direto(CAMERAS);
        direto(FOGOS);
        ModeloFalso modelo = new ModeloFalso();
        abrir(modelo);
        String parafrase = "Determina o monitoramento por vídeo nas unidades escolares.";
        amb.s.semelhanca().configurarLimiar(adm, 50);
        Analise a = amb.s.semelhanca().analisar(adm, parafrase, null);
        assertEquals(List.of("por palavras", "por significado"), a.metodos());
        assertEquals(1, a.semelhancas().size(), "só a de câmeras");
        Semelhanca s = a.semelhancas().getFirst();
        int lexica = s.notasPorMetodo().get("por palavras");
        int semantica = s.notasPorMetodo().get("por significado");
        assertTrue(lexica < 50 && semantica > 90, s.notasPorMetodo().toString());
        assertEquals(Math.round((lexica + semantica) / 2.0), s.nota(), 1, "média das duas");
        assertTrue(modelo.textos.contains("a instalação de câmeras de videomonitoramento nas escolas municipais"),
                "o modelo lê a frase sem as fórmulas: " + modelo.textos);

        // os vetores ficam guardados: a segunda análise não chama o modelo de novo
        int chamadas = modelo.textos.size();
        amb.s.semelhanca().analisar(adm, parafrase, null);
        assertEquals(chamadas, modelo.textos.size());
        try (Connection c = amb.banco.conectar(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT count(*), min(modelo) FROM vetores_de_texto")) {
            rs.next();
            assertEquals(3, rs.getInt(1));
            assertEquals("falso@1", rs.getString(2));
        }
    }

    @Test
    void semModeloNaoGuardaVetores() throws Exception {
        direto(CAMERAS);
        amb.s.semelhanca().analisar(adm, CAMERAS, null);
        try (Connection c = amb.banco.conectar(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT count(*) FROM vetores_de_texto")) {
            rs.next();
            assertFalse(rs.getInt(1) > 0);
        }
    }
}
