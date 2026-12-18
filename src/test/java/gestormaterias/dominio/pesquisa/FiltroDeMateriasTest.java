package gestormaterias.dominio.pesquisa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gestormaterias.dominio.ErroDeDominio;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FiltroDeMateriasTest {
    @Test
    void padroes() {
        FiltroDeMaterias f = FiltroDeMaterias.todas();
        assertEquals(SituacaoNaPesquisa.VIGENTES, f.situacao());
        assertEquals(OrdemDaPesquisa.RECENTES_PRIMEIRO, f.ordem());
        assertEquals(Optional.empty(), f.consultaTextual());
        assertEquals(2026, FiltroDeMaterias.doExercicio(2026).exercicio());
    }

    @Test
    void consultaTextualNaoInterpretaSintaxeDigitada() {
        assertEquals("\"praça\"* \"central\"*",
                new FiltroDeMaterias.Construtor().palavras("  praça,  central ").montar().consultaTextual().get());
        // aspas, operadores e caracteres especiais do FTS5 viram texto comum ou separador
        assertEquals("\"a\"* \"OR\"* \"b\"* \"ementa\"* \"NEAR\"* \"x\"*",
                new FiltroDeMaterias.Construtor().palavras("a\" OR b ementa:* NEAR(x)").montar().consultaTextual().get());
        assertThrows(ErroDeDominio.class, () -> new FiltroDeMaterias.Construtor().palavras("*** \"").montar());
    }

    @Test
    void relevanciaSoComPalavras() {
        assertEquals(OrdemDaPesquisa.RECENTES_PRIMEIRO,
                new FiltroDeMaterias.Construtor().ordem(OrdemDaPesquisa.RELEVANCIA).montar().ordem());
        assertEquals(OrdemDaPesquisa.RELEVANCIA,
                new FiltroDeMaterias.Construtor().palavras("x").ordem(OrdemDaPesquisa.RELEVANCIA).montar().ordem());
    }

    @Test
    void intervalosValidos() {
        assertThrows(ErroDeDominio.class, () -> new FiltroDeMaterias.Construtor().geral(5, 4).montar());
        assertThrows(ErroDeDominio.class, () -> new FiltroDeMaterias.Construtor().materia(0, null).montar());
        assertThrows(ErroDeDominio.class, () -> new FiltroDeMaterias.Construtor()
                .periodo(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)).montar());
        assertThrows(ErroDeDominio.class, () -> new FiltroDeMaterias.Construtor().exercicio(26).montar());
        FiltroDeMaterias f = new FiltroDeMaterias.Construtor().geral(3, 3).montar();
        assertEquals(3, f.geralDe());
        assertEquals(f, f.alterar().montar());
    }
}
