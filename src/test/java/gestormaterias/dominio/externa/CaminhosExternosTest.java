package gestormaterias.dominio.externa;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CaminhosExternosTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "PL 001/2026|PL 001-2026",
            "Projeto de Lei|Projeto de Lei",
            "a:b*c?d|a-b-c-d",
            "'  Moção   de  aplauso  '|Moção de aplauso",
            "Indicação...|Indicação",
            "CON|_CON",
            "nul.txt|_nul.txt",
            "'...'|_",
            "''|_",
            "a\\b|a-b"})
    void nomeSeguro(String entrada, String esperado) {
        assertEquals(esperado, CaminhosExternos.nomeSeguro(entrada));
    }

    @org.junit.jupiter.api.Test
    void nomeLongoECortado() {
        String nome = CaminhosExternos.nomeSeguro("x".repeat(200));
        assertEquals(80, nome.length());
    }
}
