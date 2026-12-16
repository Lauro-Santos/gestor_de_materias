package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LeituraEDatasTest {
    @TempDir
    Path pasta;

    @Test
    void textoGravadoOrdenaComoACronologia() {
        List<Instant> instantes = List.of(
                Instant.parse("2026-12-15T13:00:00Z"),
                Instant.parse("2026-12-15T13:00:00.000001Z"),
                Instant.parse("2026-12-15T13:00:00.5Z"),
                Instant.parse("2026-12-15T13:00:01Z"),
                Instant.parse("2027-01-01T00:00:00Z"));
        List<String> textos = new ArrayList<>(instantes.stream().map(Jdbc::formatar).toList());
        List<String> ordenados = new ArrayList<>(textos);
        ordenados.sort(null);
        assertEquals(textos, ordenados);
        assertTrue(textos.stream().allMatch(t -> t.length() == "2026-12-15T13:00:00.000000Z".length()));
        assertEquals(instantes, textos.stream().map(Jdbc::instante).toList());
    }

    @Test
    void leituraNaoGravaENaoEsperaPorGravacao() throws Exception {
        BancoSqlite banco = BancoSqlite.abrir(pasta.resolve("protocolo.db"));
        UnidadeDeTrabalhoSqlite uow = new UnidadeDeTrabalhoSqlite(banco);
        ServicoDeTipos tipos = new ServicoDeTipos(uow, () -> Instant.parse("2026-12-15T13:00:00Z"));
        tipos.cadastrar("Projeto de Lei", "PL", null);

        TipoDeMateria novo = TipoDeMateria.novo("Indicação", "IND", null, Instant.now());
        assertThrows(ErroDePersistencia.class, () -> uow.ler(r -> {
            r.tipos().salvar(novo);
            return null;
        }));

        // uma gravação longa em curso, segurando a trava de escrita
        CountDownLatch gravando = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        Thread escritor = Thread.ofVirtual().start(() -> uow.executar(r -> {
            r.tipos().salvar(TipoDeMateria.novo("Requerimento", "REQ", null, Instant.now()));
            gravando.countDown();
            try {
                liberar.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));
        gravando.await();
        try {
            List<TipoDeMateria> lidos = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> tipos.listar(true));
            assertEquals(List.of("Projeto de Lei"), lidos.stream().map(TipoDeMateria::nome).toList(),
                    "a leitura vê o último estado confirmado, sem esperar a gravação em curso");
        } finally {
            liberar.countDown();
            escritor.join();
        }
        assertEquals(2, tipos.listar(true).size());
    }
}
