package gestormaterias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Abertura, fechamento e erro não tratado nos logs técnicos (§13 RNF029). */
class SistemaLogsTest {
    @TempDir
    Path pasta;

    List<String> linhas() throws IOException {
        try (Stream<Path> s = Files.list(pasta.resolve("logs"))) {
            Path unico = s.findFirst().orElseThrow();
            return Files.readAllLines(unico, StandardCharsets.UTF_8);
        }
    }

    @Test
    @DisplayName("abertura e fechamento registrados; erro não tratado vai para o log e o tratador volta ao anterior")
    void aberturaEFechamento() throws Exception {
        Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        try (Sistema sis = Sistema.abrir(pasta)) {
            assertEquals(pasta.resolve("logs"), sis.registroTecnico().pasta());
            Thread t = new Thread(() -> {
                throw new IllegalStateException("falha de teste em /home/fulano/x.pdf");
            }, "tarefa-de-teste");
            t.start();
            t.join();
        }
        assertEquals(antes, Thread.getDefaultUncaughtExceptionHandler());
        List<String> l = linhas();
        assertTrue(l.get(0).contains(" INFO  [") && l.get(0).contains("] aplicativo.aberto versao="), l.get(0));
        assertTrue(l.get(0).contains(" reservas_descartadas=0 copias_refeitas=0 copias_com_problema=0 ms="), l.get(0));
        assertTrue(l.stream().anyMatch(x -> x.contains(" ERRO  [tarefa-de-teste] erro.nao_tratado")), l.toString());
        assertTrue(l.contains("    java.lang.IllegalStateException: falha de teste em <caminho>"), l.toString());
        assertTrue(l.getLast().contains("] aplicativo.fechado minutos_aberto=0"), l.getLast());
        assertFalse(String.join("\n", l).contains("fulano"));
    }
}
