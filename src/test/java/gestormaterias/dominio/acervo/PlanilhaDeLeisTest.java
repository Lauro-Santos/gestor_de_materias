package gestormaterias.dominio.acervo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Leitura das planilhas de leis e regras dos dados da lei (§9), com dados fictícios. */
class PlanilhaDeLeisTest {
    static final String VILA = "Município de Vila Serena (SP)";

    @Test
    void colunasEmQualquerOrdemESemAcento() {
        PlanilhaDeLeis.Leitura l = PlanilhaDeLeis.interpretar(List.of(
                List.of("", "", ""),
                List.of("Ementa", "ANO", "Nº", "Tipo", "Situação", "Publicação", "Link", "Observações", "Autor"),
                List.of("Dispõe sobre a coleta seletiva.", "2020", "1.234", "Lei", "vigente", "10/03/2020",
                        "https://leis.exemplo.org/1234", "", "Fulano"),
                List.of("", "", "", ""),
                List.of("Institui o Código de Posturas.", "", "12/2019", "LC", "Revogada parcialmente", "2019-05-02",
                        "", "revogada em parte pela LC 20/2021")), VILA);
        assertEquals(List.of("Autor"), l.ignoradas());
        assertEquals(2, l.linhas().size());
        DadosDaLei a = l.linhas().get(0).dados();
        assertEquals(3, l.linhas().get(0).linha(), "número da linha na planilha, contando o cabeçalho");
        assertEquals(new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, 1234, 2020, "Dispõe sobre a coleta seletiva.",
                LocalDate.of(2020, 3, 10), SituacaoDaLei.VIGENTE, null, "https://leis.exemplo.org/1234"), a);
        DadosDaLei b = l.linhas().get(1).dados();
        assertEquals(TipoNormativo.LEI_COMPLEMENTAR, b.tipo());
        assertEquals(12, b.numero());
        assertEquals(2019, b.ano(), "o ano veio do número 12/2019");
        assertEquals(SituacaoDaLei.PARCIALMENTE_REVOGADA, b.situacao());
        assertEquals("revogada em parte pela LC 20/2021", b.notaDaSituacao());
        assertEquals("Lei Complementar nº 12/2019", b.identificacao());
    }

    @Test
    void erroEmUmaLinhaNaoImpedeAsOutrasENadaEAdivinhado() {
        PlanilhaDeLeis.Leitura l = PlanilhaDeLeis.interpretar(List.of(
                List.of("tipo", "numero", "ano", "ementa", "situacao", "publicacao", "jurisdicao"),
                List.of("Portaria", "1", "2020", "x", "", "", ""),
                List.of("Lei", "doze", "2020", "Ementa válida.", "", "", ""),
                List.of("Lei", "12/2021", "2020", "Ementa válida.", "", "", ""),
                List.of("Lei", "5", "2020", "Ementa válida.", "em estudo", "", ""),
                List.of("Lei", "5", "2020", "Ementa válida.", "", "31/02/2020", ""),
                List.of("Lei", "5", "2020", "", "", "", "Estado de São Paulo"),
                List.of("Lei", "7", "2020", "Ementa válida.", "", "", "Estado de São Paulo"),
                List.of("Lei", "8", "2020", "Ementa válida.")), VILA);
        List<String> erros = l.linhas().stream().map(PlanilhaDeLeis.Linha::erro).toList();
        assertTrue(erros.get(0).contains("tipo não reconhecido"), erros.get(0));
        assertTrue(erros.get(1).contains("número não reconhecido"), erros.get(1));
        assertTrue(erros.get(2).contains("diferente"), erros.get(2));
        assertTrue(erros.get(3).contains("situação não reconhecida"), erros.get(3));
        assertTrue(erros.get(4).contains("data não reconhecida"), erros.get(4));
        assertTrue(erros.get(5).contains("ementa"), erros.get(5));
        assertNull(erros.get(6));
        assertEquals("Estado de São Paulo", l.linhas().get(6).dados().jurisdicao());
        assertEquals(VILA, l.linhas().get(7).dados().jurisdicao(), "coluna vazia: a jurisdição padrão");
        PlanilhaDeLeis.Linha semJurisdicao = PlanilhaDeLeis.interpretar(List.of(List.of("tipo", "numero", "ano", "ementa"),
                List.of("Lei", "8", "2020", "Ementa válida.")), null).linhas().getFirst();
        assertTrue(semJurisdicao.erro().contains("jurisdição vazia"), "sem município nos Dados da Câmara e sem coluna");
        assertEquals(SituacaoDaLei.DESCONHECIDA, l.linhas().get(6).dados().situacao(), "vazio: não informada");
    }

    @Test
    void cabecalhoSemColunasObrigatorias() {
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> PlanilhaDeLeis.interpretar(List.of(
                List.of("lei", "assunto"), List.of("1", "x")), VILA));
        assertTrue(e.getMessage().contains("tipo, numero, ano, ementa"), e.getMessage());
        assertThrows(ErroDeDominio.class, () -> PlanilhaDeLeis.interpretar(List.of(), VILA));
    }

    @Test
    void tiposSituacoesEValidacoes() {
        assertEquals(Optional.of(TipoNormativo.EMENDA_A_LEI_ORGANICA), TipoNormativo.reconhecer("emenda a lei organica"));
        assertEquals(Optional.of(TipoNormativo.DECRETO_LEGISLATIVO), TipoNormativo.reconhecer("DL"));
        assertEquals(Optional.of(TipoNormativo.LEI_ORDINARIA), TipoNormativo.reconhecer("Lei Municipal"));
        assertEquals(Optional.of(TipoNormativo.RESOLUCAO), TipoNormativo.reconhecer("RESOLUÇÃO"));
        assertTrue(TipoNormativo.reconhecer("Projeto de Lei").isEmpty(), "projeto não é lei");
        assertEquals(Optional.of(SituacaoDaLei.REVOGADA), SituacaoDaLei.reconhecer("Revogada"));
        assertEquals(Optional.of(SituacaoDaLei.DESCONHECIDA), SituacaoDaLei.reconhecer(" "));
        assertThrows(ErroDeDominio.class, () -> new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, 1, 2020, "x", null,
                null, null, "javascript:alert(1)"));
        assertThrows(ErroDeDominio.class, () -> new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, 0, 2020, "x", null,
                null, null, null));
        assertThrows(ErroDeDominio.class, () -> new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, 1, 1700, "x", null,
                null, null, null));
        DadosDaLei a = new DadosDaLei("MUNICÍPIO DE VILA SERENA (SP)", TipoNormativo.LEI_ORDINARIA, 1, 2020, "x",
                null, null, null, null);
        DadosDaLei b = new DadosDaLei(VILA, TipoNormativo.LEI_ORDINARIA, 1, 2020, "y", null, null, null, null);
        assertEquals(a.chave(), b.chave(), "a identidade não depende de acentos e maiúsculas na jurisdição");
        assertEquals(SituacaoDaLei.DESCONHECIDA, a.situacao());
    }
}
