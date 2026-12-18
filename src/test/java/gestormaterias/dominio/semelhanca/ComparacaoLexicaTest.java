package gestormaterias.dominio.semelhanca;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ComparacaoLexicaTest {
    /** Radical simples para o domínio não depender do Lucene: tira o plural em "s". */
    static final Radical PLURAL = p -> p.length() > 3 && p.endsWith("s") ? p.substring(0, p.length() - 1) : p;

    final PreparadorDeTexto preparador = new PreparadorDeTexto(PLURAL);
    final ComparacaoLexica lexica = new ComparacaoLexica(preparador);

    List<String> raizes(String t) {
        return preparador.preparar(t).termos().stream().map(TextoPreparado.Termo::raiz).toList();
    }

    @Test
    void tiraFormulasPalavrasSemConteudoEAcentos() {
        assertEquals(List.of("instalacao", "camera", "escola", "municipai"),
                raizes("Dispõe sobre a instalação de câmeras nas escolas municipais e dá outras providências."));
        assertEquals(List.of("proibe", "fogo"), raizes("Proíbe fogos no âmbito do Município"));
        // números ficam, sem zeros à esquerda; letras soltas saem
        assertEquals(List.of("altera", "lei", "1", "234", "2020"), raizes("Altera a Lei nº 01.234/2020"));
        assertEquals(List.of(), raizes("Dispõe sobre e dá outras providências."));
        assertEquals(List.of(), raizes(null));
    }

    @Test
    void textoParaOModeloTiraSoAsFormulas() {
        assertEquals("a instalação de câmeras nas escolas",
                preparador.preparar("Dispõe sobre a instalação de câmeras nas escolas e dá outras providências.").paraModelo());
    }

    @Test
    void ementasIguaisValemUmEDiferentesQuaseZero() {
        String e = "Dispõe sobre a instalação de câmeras nas escolas municipais.";
        List<MetodoDeComparacao.Nota> n = lexica.comparar(e, List.of(e,
                "Concede título de cidadão honorário ao senhor João.", "Dispõe sobre fraldários e dá outras providências."));
        assertEquals(1.0, n.get(0).valor(), 1e-9);
        assertEquals(0.0, n.get(1).valor(), 0.05);
        assertEquals(0.0, n.get(2).valor(), 0.05, "a fórmula comum não aproxima as ementas");
    }

    @Test
    void mesmaPalavraComESemAcentoContaComoIgual() {
        Radical acentoDiferente = p -> p.replace("ç", "c-cedilha"); // raízes diferentes com e sem acento
        ComparacaoLexica l = new ComparacaoLexica(new PreparadorDeTexto(acentoDiferente));
        assertEquals(1.0, l.comparar("Instalação de câmeras", List.of("instalaçao de cameras")).getFirst().valor(), 1e-9);
    }

    @Test
    void palavrasRarasPesamMaisEAparecemPrimeiroNaExplicacao() {
        List<String> candidatas = List.of(
                "Denomina rua no bairro centro.", "Pavimenta rua no bairro centro.", "Ilumina rua no bairro centro.",
                "Videomonitoramento no bairro norte.");
        List<MetodoDeComparacao.Nota> n = lexica.comparar("Videomonitoramento na rua do bairro centro.", candidatas);
        // "rua", "bairro" e "centro" aparecem em quase todas; "videomonitoramento" é rara
        assertTrue(n.get(3).valor() > 0.4, "a palavra rara pesa: " + n.get(3).valor());
        assertEquals("videomonitoramento", n.get(3).emComum().getFirst());
        // "bairro" está nas cinco ementas; "centro" e "rua", em quatro (empate: ordem alfabética)
        assertEquals(List.of("centro", "rua", "bairro"), n.get(0).emComum());
    }

    @Test
    void trigramasToleramErroDeDigitacao() {
        double comErro = lexica.comparar("Instalação de câmeras", List.of("Instalação de câmaras")).getFirst().valor();
        double sem = lexica.comparar("Instalação de câmeras", List.of("Instalação de semáforos")).getFirst().valor();
        assertTrue(comErro > sem, comErro + " > " + sem);
    }

    @Test
    void semPalavrasComConteudoNotaZero() {
        assertEquals(0.0, lexica.comparar("Dispõe sobre.", List.of("Dispõe sobre.")).getFirst().valor());
        assertEquals(List.of(), lexica.comparar("Câmeras", List.of()));
    }

    @Test
    void combinacaoPorMediaPonderada() {
        assertEquals(82, CombinacaoDeNotas.PESOS_IGUAIS.combinar(Map.of("lexico", 0.82)));
        assertEquals(60, CombinacaoDeNotas.PESOS_IGUAIS.combinar(Map.of("lexico", 0.4, "semantico", 0.8)));
        assertEquals(70, new CombinacaoDeNotas(Map.of("semantico", 3.0)).combinar(Map.of("lexico", 0.4, "semantico", 0.8)));
        assertThrows(IllegalArgumentException.class, () -> new CombinacaoDeNotas(Map.of("lexico", 0.0)));
        assertThrows(IllegalArgumentException.class, () -> CombinacaoDeNotas.PESOS_IGUAIS.combinar(Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new MetodoDeComparacao.Nota(1.2, List.of()));
    }
}
