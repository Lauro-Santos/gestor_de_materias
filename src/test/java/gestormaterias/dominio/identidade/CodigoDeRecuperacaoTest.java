package gestormaterias.dominio.identidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CodigoDeRecuperacaoTest {
    @Test
    void formatoEDigitacao() {
        SecureRandom rnd = new SecureRandom();
        String c = CodigoDeRecuperacao.gerar(rnd);
        assertTrue(c.matches("([0-9A-HJKMNP-TV-Z]{4}-){5}[0-9A-HJKMNP-TV-Z]{4}"), c);
        assertNotEquals(c, CodigoDeRecuperacao.gerar(rnd));
        String canonico = c.replace("-", "");
        assertEquals(Optional.of(canonico), CodigoDeRecuperacao.normalizar(c));
        assertEquals(Optional.of(canonico), CodigoDeRecuperacao.normalizar(" " + c.toLowerCase().replace("-", " ") + " "));
        assertEquals(Optional.of("0110" + "2".repeat(20)), CodigoDeRecuperacao.normalizar("OIL0-" + "2".repeat(20)),
                "O, I e L lidos como 0, 1 e 1");
        assertEquals(Optional.empty(), CodigoDeRecuperacao.normalizar("U" + "2".repeat(23)), "U não existe no alfabeto");
        assertEquals(Optional.empty(), CodigoDeRecuperacao.normalizar("2".repeat(23)));
        assertEquals(Optional.empty(), CodigoDeRecuperacao.normalizar(null));
    }

    @Test
    void bloqueioPorCodigosErrados() {
        Instant t0 = Instant.parse("2026-12-21T12:00:00Z");
        CodigoDeRecuperacao.Estado e = CodigoDeRecuperacao.Estado.gerado(CodigoDeRecuperacao.Tipo.CAMARA, "h", t0, "u");
        for (int i = 0; i < PoliticaDeBloqueio.TENTATIVAS - 1; i++) {
            e = e.comTentativaErrada(t0);
            assertFalse(e.bloqueado(t0));
        }
        e = e.comTentativaErrada(t0);
        assertTrue(e.bloqueado(t0));
        assertFalse(e.bloqueado(t0.plus(PoliticaDeBloqueio.DURACAO)));
        assertEquals(1, e.comTentativaErrada(t0.plus(PoliticaDeBloqueio.DURACAO)).tentativasErradas(),
                "vencido o bloqueio, a contagem recomeça");
        assertFalse(e.usado().vigente());
    }
}
