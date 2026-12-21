package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.acervo.ServicoDeAcervo;
import gestormaterias.aplicacao.acervo.ServicoDeAcervo.Destino;
import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca.Analise;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.acervo.DadosDaLei;
import gestormaterias.dominio.acervo.FiltroDeLeis;
import gestormaterias.dominio.acervo.Lei;
import gestormaterias.dominio.acervo.SituacaoDaLei;
import gestormaterias.dominio.acervo.TipoNormativo;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.semelhanca.LeiSemelhante;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Acervo de leis colocado à mão (§9) e alerta de leis semelhantes nos Projetos de Lei (§8, AC06). */
class AcervoSqliteTest {
    static final String VILA = "Município de Vila Serena (SP)";
    static final String COLETA = "Dispõe sobre a coleta seletiva de lixo reciclável nos bairros do município.";
    static final String COLETA_PL = "Institui a coleta seletiva de lixo reciclável nos bairros e dá outras providências.";

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String req;
    String ana;

    @BeforeEach
    void abrir() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), () -> Instant.parse("2026-12-15T13:15:00Z"));
        adm = amb.adm;
        amb.s.instituicao().alterar(adm, new DadosInstitucionais("Câmara Municipal de Vila Serena", null, "Vila Serena",
                "SP", null, null, Set.of()));
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    static DadosDaLei lei(int numero, int ano, String ementa) {
        return new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, numero, ano, ementa, LocalDate.of(ano, 3, 10),
                SituacaoDaLei.VIGENTE, null, null);
    }

    EventoDeAuditoria ultimo(AcaoAuditada acao) {
        return amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(30)).stream().filter(e -> e.acao() == acao)
                .findFirst().orElseThrow();
    }

    @Test
    @DisplayName("cadastro manual, duplicidade, alteração e exclusão auditadas")
    void cadastroManual() {
        assertEquals(VILA, amb.s.acervo().jurisdicaoPadrao(adm).orElseThrow());
        Lei l = amb.s.acervo().cadastrar(adm, lei(12, 2020, COLETA), null);
        assertEquals("Lei Ordinária nº 12/2020", l.identificacao());
        assertEquals(Lei.CADASTRO_MANUAL, l.fonte());
        assertEquals(COLETA, ultimo(AcaoAuditada.LEI_CADASTRADA).depois().get("ementa"));

        DadosDaLei mesma = new DadosDaLei("MUNICIPIO DE VILA SERENA (SP)", TipoNormativo.LEI_ORDINARIA, 12, 2020, "x",
                null, null, null, null);
        assertThrows(RegistroDuplicado.class, () -> amb.s.acervo().cadastrar(adm, mesma, null));
        amb.s.acervo().cadastrar(adm, new DadosDaLei(VILA, TipoNormativo.LEI_COMPLEMENTAR, 12, 2020, "Outra lei.",
                null, null, null, null), null); // outro tipo, mesma numeração: outra lei

        DadosDaLei revogada = new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, 12, 2020, COLETA,
                LocalDate.of(2020, 3, 10), SituacaoDaLei.REVOGADA, "revogada pela Lei nº 40/2024", null);
        amb.s.acervo().alterar(adm, l.id(), revogada);
        EventoDeAuditoria alt = ultimo(AcaoAuditada.LEI_ALTERADA);
        assertEquals("vigente", alt.antes().get("situação"));
        assertEquals("revogada", alt.depois().get("situação"));
        assertFalse(alt.depois().containsKey("ementa"), "só o que mudou");
        assertEquals(SituacaoDaLei.REVOGADA, amb.s.acervo().buscar(adm, l.id()).orElseThrow().dados().situacao());

        amb.s.acervo().excluir(adm, l.id());
        assertTrue(amb.s.acervo().buscar(adm, l.id()).isEmpty());
        assertEquals("Lei Ordinária nº 12/2020", ultimo(AcaoAuditada.LEI_EXCLUIDA).antes().get("lei"));
        assertEquals(1, amb.s.acervo().quantidade(adm));
    }

    @Test
    @DisplayName("permissões: consultar pesquisa; só \"gerir acervo\" cadastra")
    void permissoes() {
        Sessao leitor = amb.operador("leitor", Permissao.CONSULTAR);
        Sessao gestor = amb.operador("acervista", Permissao.GERIR_ACERVO);
        Sessao nada = amb.operador("protocolista", Permissao.PROTOCOLAR);
        assertThrows(AcessoNegado.class, () -> amb.s.acervo().cadastrar(leitor, lei(1, 2020, COLETA), null));
        Lei l = amb.s.acervo().cadastrar(gestor, lei(1, 2020, COLETA), null);
        assertEquals(1, amb.s.acervo().pesquisar(leitor, FiltroDeLeis.TODAS, 1).total());
        assertThrows(AcessoNegado.class, () -> amb.s.acervo().pesquisar(nada, FiltroDeLeis.TODAS, 1));
        assertThrows(AcessoNegado.class, () -> amb.s.acervo().excluir(leitor, l.id()));
    }

    @Test
    @DisplayName("PDF opcional: texto lido para a pesquisa, PDF não repete entre leis, filtros")
    void pdfEPesquisa() {
        Path pdf = Pdfs.comTexto(pasta.resolve("lei-12.pdf"), "Art. 1º Fica criado o programa Bairro Limpo.");
        Lei l = amb.s.acervo().cadastrar(adm, lei(12, 2020, COLETA), pdf);
        assertTrue(l.pdf().isPresent());
        assertEquals("lei-12.pdf", l.nomeArquivo());
        assertTrue(Files.isRegularFile(amb.s.acervo().caminhoDoPdf(adm, l.id()).orElseThrow()));
        assertTrue(amb.s.acervo().textoDoPdf(adm, l.id()).orElseThrow().descricao().startsWith("com texto"));
        assertThrows(RegistroDuplicado.class, () -> amb.s.acervo().cadastrar(adm, lei(13, 2020, "Outra."), pdf),
                "o mesmo PDF como texto de duas leis");
        amb.s.acervo().cadastrar(adm, new DadosDaLei(VILA, TipoNormativo.RESOLUCAO, 3, 2018,
                "Aprova o Regimento Interno da Câmara.", null, SituacaoDaLei.DESCONHECIDA, null, null), null);

        ServicoDeAcervo.Pagina p = amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("bairro limpo"), 1);
        assertEquals(List.of(l.id()), p.leis().stream().map(Lei::id).toList(), "achada pelo texto do PDF");
        assertTrue(p.trecho(l.id()).orElseThrow().contains("[Bairro] [Limpo]"), p.trecho(l.id()).orElseThrow());
        assertEquals(0, amb.s.acervo().pesquisar(adm,
                new FiltroDeLeis("bairro limpo", false, null, null, null, null, null), 1).total(), "só na ementa");
        assertEquals(1, amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("reciclavel"), 1).total(), "sem acento");
        assertEquals(1, amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("LO 12/2020"), 1).total(), "pela sigla");
        assertEquals(1, amb.s.acervo().pesquisar(adm,
                new FiltroDeLeis(null, false, TipoNormativo.RESOLUCAO, null, null, null, null), 1).total());
        assertEquals(1, amb.s.acervo().pesquisar(adm,
                new FiltroDeLeis(null, false, null, null, 2019, 2030, SituacaoDaLei.VIGENTE), 1).total());
        assertEquals(0, amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("\"; DROP"), 1).total(),
                "texto digitado não vira sintaxe da busca");

        Lei semPdf = amb.s.acervo().removerPdf(adm, l.id());
        assertTrue(semPdf.pdf().isEmpty());
        assertEquals(0, amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("bairro limpo"), 1).total());
        assertTrue(amb.s.acervo().anexarPdf(adm, l.id(), pdf).pdf().isPresent(), "o PDF volta para a mesma lei");
    }

    @Test
    @DisplayName("planilha: prévia com novas, iguais, divergentes, repetidas e erros; só as novas são gravadas")
    void planilha() throws Exception {
        amb.s.acervo().cadastrar(adm, lei(1, 2019, "Denomina a Praça das Flores."), null);
        amb.s.acervo().cadastrar(adm, lei(2, 2019, "Institui o Dia do Ciclista."), null);
        Path csv = pasta.resolve("leis.csv");
        Files.writeString(csv, """
                tipo;número;ano;ementa;publicação;situação
                Lei;1;2019;Denomina a Praça das Flores.;10/03/2019;vigente
                Lei;2;2019;Institui o Dia do Ciclista.;10/03/2019;revogada
                Lei;3;2019;Dispõe sobre a feira livre.;;
                Lei;3;2019;Dispõe sobre a feira livre.;;
                Portaria;4;2019;Nomeia servidor.;;
                LC;5/2020;;Dispõe sobre o plano diretor.;02/05/2020;revogada em parte
                """);
        ServicoDeAcervo.Previa p = amb.s.acervo().prever(adm, csv);
        assertEquals(List.of(Destino.JA_CADASTRADA, Destino.DIVERGENTE, Destino.NOVA, Destino.REPETIDA, Destino.ERRO,
                Destino.NOVA), p.linhas().stream().map(ServicoDeAcervo.LinhaDaPrevia::destino).toList());
        assertEquals("vigente", p.linhas().get(1).diferencas().get("situação")[0]);
        assertEquals("revogada", p.linhas().get(1).diferencas().get("situação")[1]);
        assertEquals(2, amb.s.acervo().quantidade(adm), "a prévia não grava nada");

        assertEquals(2, amb.s.acervo().importar(adm, p));
        assertEquals(4, amb.s.acervo().quantidade(adm));
        Lei plano = amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("plano diretor"), 1).leis().getFirst();
        assertEquals("planilha leis.csv", plano.fonte());
        assertEquals(VILA, plano.dados().jurisdicao(), "jurisdição dos Dados da Câmara");
        assertEquals(SituacaoDaLei.VIGENTE, amb.s.acervo().pesquisar(adm, FiltroDeLeis.palavras("ciclista"), 1)
                .leis().getFirst().dados().situacao(), "a divergente não é alterada");
        EventoDeAuditoria ev = ultimo(AcaoAuditada.LEIS_IMPORTADAS);
        assertEquals("2", ev.depois().get("leis cadastradas"));
        assertEquals("1", ev.depois().get("linhas ignoradas: divergente"));

        assertEquals(0, amb.s.acervo().prever(adm, csv).quantas(Destino.NOVA), "importar de novo não duplica");
        assertThrows(gestormaterias.dominio.ErroDeDominio.class,
                () -> amb.s.acervo().importar(adm, amb.s.acervo().prever(adm, csv)));
    }

    String rascunho(String tipo, String ementa) {
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.criar(pasta.resolve("r" + System.nanoTime() + ".pdf"), 1,
                "pdf " + System.nanoTime())).rascunho();
        amb.s.rascunhos().salvar(adm, r.id(), tipo, ementa, List.of(ana));
        return r.id();
    }

    @Test
    @DisplayName("Projeto de Lei: lei semelhante em alerta separado, conferida e auditada (AC06)")
    void alertaDeLeisNoProjetoDeLei() {
        assertTrue(amb.s.tipos().comparaComLeis(adm, pl), "tipo novo \"Projeto de Lei\" já compara");
        assertFalse(amb.s.tipos().comparaComLeis(adm, req));
        Lei coleta = amb.s.acervo().cadastrar(adm, lei(12, 2020, COLETA), null);
        amb.s.acervo().cadastrar(adm, lei(13, 2020, "Concede título de cidadão honorário."), null);

        Analise a = amb.s.semelhanca().analisar(adm, COLETA_PL, null, pl);
        assertTrue(a.comparouLeis());
        assertEquals(2, a.leisComparadas());
        assertEquals(1, a.leis().size());
        LeiSemelhante ls = a.leis().getFirst();
        assertEquals(coleta.id(), ls.leiId());
        assertEquals("Lei Ordinária nº 12/2020", ls.identificacao());
        assertEquals("vigente", ls.situacao());
        assertEquals(Lei.CADASTRO_MANUAL, ls.fonte());
        assertTrue(a.semelhancas().isEmpty(), "lei não aparece como matéria");
        assertFalse(amb.s.semelhanca().analisar(adm, COLETA_PL, null, req).comparouLeis());

        String r = rascunho(pl, COLETA_PL);
        SemelhancasAConfirmar e = assertThrows(SemelhancasAConfirmar.class,
                () -> amb.s.materias().protocolar(adm, r, Set.of()));
        assertEquals(1, e.leis().size());
        assertTrue(e.getMessage().contains("1 lei do acervo"), e.getMessage());
        assertEquals(0, amb.s.numeracao().consultar(adm, gestormaterias.dominio.numeracao.Escopo.geral(2026))
                .maiorAtribuido(), "nada reservado");
        Materia m = amb.s.materias().protocolar(adm, r, Set.of(coleta.id()));
        assertEquals("Lei Ordinária nº 12/2020 (" + ls.nota() + ")",
                ultimo(AcaoAuditada.MATERIA_PROTOCOLADA).depois().get("leis do acervo semelhantes conferidas"));

        // requerimento com a mesma ementa: não compara com leis, mas compara com a matéria
        String r2 = rascunho(req, COLETA_PL);
        SemelhancasAConfirmar e2 = assertThrows(SemelhancasAConfirmar.class,
                () -> amb.s.materias().protocolar(adm, r2, Set.of()));
        assertTrue(e2.leis().isEmpty());
        assertEquals(m.id(), e2.semelhancas().getFirst().materiaId());

        amb.s.tipos().definirComparaComLeis(adm, pl, false);
        assertFalse(amb.s.semelhanca().analisar(adm, COLETA_PL, null, pl).comparouLeis());
        assertEquals("não", ultimo(AcaoAuditada.TIPO_COMPARA_COM_LEIS).depois().get("compara com as leis do acervo"));
    }

    @Test
    @DisplayName("PDF digitalizado da lei entra na fila do OCR")
    void pdfDaLeiNoOcrPendente() {
        Path digit = Pdfs.digitalizado(pasta.resolve("lei-dig.pdf"), "Lei digitalizada");
        Lei l = amb.s.acervo().cadastrar(adm, lei(20, 2021, "Dispõe sobre a arborização urbana."), digit);
        assertTrue(amb.s.acervo().textoDoPdf(adm, l.id()).orElseThrow().aguardaOcr());
        assertEquals(1, amb.s.pesquisa().situacaoDosTextos(adm).aguardandoOcr());
    }
}
