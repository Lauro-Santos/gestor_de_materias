package gestormaterias.infraestrutura;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gestormaterias.dominio.ErroDeDominio;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TravaDeInstanciaTest {
    @TempDir
    Path pasta;

    @Test
    void segundaInstanciaERecusadaAteAPrimeiraFechar() {
        TravaDeInstancia primeira = TravaDeInstancia.obter(pasta);
        assertThrows(ErroDeDominio.class, () -> TravaDeInstancia.obter(pasta));
        primeira.close();
        assertDoesNotThrow(() -> TravaDeInstancia.obter(pasta).close());
    }
}
