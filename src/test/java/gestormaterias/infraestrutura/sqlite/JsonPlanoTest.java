package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonPlanoTest {

    @Test
    void idaEVoltaPreservandoOrdemECaracteresEspeciais() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("ementa", "Dispõe sobre \"aspas\", barra \\ e\nquebra de linha\t\u0001");
        m.put("autores", "Ana; José");
        m.put("sigla", null);
        m.put("a", "");
        String json = JsonPlano.escrever(m);
        Map<String, String> lido = JsonPlano.ler(json);
        assertEquals(m, lido);
        assertEquals(List.of("ementa", "autores", "sigla", "a"), List.copyOf(lido.keySet()));
    }

    @Test
    void vazio() {
        assertNull(JsonPlano.escrever(Map.of()));
        assertEquals(Map.of(), JsonPlano.ler(null));
        assertEquals(Map.of(), JsonPlano.ler("{}"));
        assertEquals(Map.of("x", "ç"), JsonPlano.ler(" { \"x\" : \"\\u00e7\" } "));
    }
}
