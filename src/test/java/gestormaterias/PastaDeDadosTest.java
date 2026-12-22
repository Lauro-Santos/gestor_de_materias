package gestormaterias;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PastaDeDadosTest {

    private static final Path CASA = Path.of("/casa/ana").toAbsolutePath();
    private static final Path ATUAL = Path.of("/projeto").toAbsolutePath();
    private static final Map<String, String> INSTALADO_LINUX = Map.of(PastaDeDados.PROPRIEDADE_INSTALADO, "true",
            "os.name", "Linux", "user.home", CASA.toString());

    @Test
    void foraDoInstaladorContinuaDadosDeTesteNaPastaAtual() {
        assertEquals(ATUAL.resolve("dados-de-teste"),
                PastaDeDados.resolver(new String[0], Map.of(), Map.of("os.name", "Linux"), ATUAL));
    }

    @Test
    void argumentoVemAntesDeTudo() {
        Path outra = Path.of("/dados/camara").toAbsolutePath();
        assertEquals(outra, PastaDeDados.resolver(new String[] {outra.toString()},
                Map.of(PastaDeDados.VARIAVEL, "/outra"), INSTALADO_LINUX, ATUAL));
    }

    @Test
    void variavelDeAmbienteVemAntesDoPadraoDoInstalado() {
        Path disco = Path.of("/mnt/dados").toAbsolutePath();
        assertEquals(disco, PastaDeDados.resolver(new String[0], Map.of(PastaDeDados.VARIAVEL, disco.toString()),
                INSTALADO_LINUX, ATUAL));
    }

    @Test
    void instaladoNoLinuxUsaXdgOuLocalShare() {
        assertEquals(CASA.resolve(".local/share/GestorDeMaterias"),
                PastaDeDados.resolver(new String[0], Map.of(), INSTALADO_LINUX, ATUAL));
        Path xdg = Path.of("/xdg").toAbsolutePath();
        assertEquals(xdg.resolve("GestorDeMaterias"),
                PastaDeDados.resolver(new String[0], Map.of("XDG_DATA_HOME", xdg.toString()), INSTALADO_LINUX, ATUAL));
    }

    @Test
    void instaladoNoWindowsUsaLocalAppData() {
        Path local = Path.of("/Users/ana/AppData/Local").toAbsolutePath();
        assertEquals(local.resolve("GestorDeMaterias"),
                PastaDeDados.padraoDoSistema("Windows 11", CASA, Map.of("LOCALAPPDATA", local.toString())));
        assertEquals(CASA.resolve("AppData").resolve("Local").resolve("GestorDeMaterias"),
                PastaDeDados.padraoDoSistema("Windows 11", CASA, Map.of()));
    }

    @Test
    void instaladoNoMacUsaApplicationSupport() {
        assertEquals(CASA.resolve("Library").resolve("Application Support").resolve("GestorDeMaterias"),
                PastaDeDados.padraoDoSistema("Mac OS X", CASA, Map.of()));
    }
}
