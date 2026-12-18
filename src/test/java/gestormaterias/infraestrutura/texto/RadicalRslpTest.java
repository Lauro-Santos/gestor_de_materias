package gestormaterias.infraestrutura.texto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class RadicalRslpTest {
    final RadicalRslp rslp = new RadicalRslp();

    @Test
    void reduzFlexoesEDerivacoesAMesmaRaiz() {
        assertEquals(rslp.raiz("denominação"), rslp.raiz("denomina"));
        assertEquals(rslp.raiz("denomina"), rslp.raiz("denominar"));
        assertEquals(rslp.raiz("escolas"), rslp.raiz("escola"));
        assertEquals(rslp.raiz("municipais"), rslp.raiz("municipal"));
        assertEquals(rslp.raiz("públicas"), rslp.raiz("pública"));
        assertNotEquals(rslp.raiz("escola"), rslp.raiz("estrada"));
        assertEquals("1234", rslp.raiz("1234"));
    }
}
