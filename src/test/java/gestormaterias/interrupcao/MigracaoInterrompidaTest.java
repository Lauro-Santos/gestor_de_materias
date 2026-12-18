package gestormaterias.interrupcao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.interrupcao.MigracaoInterrompida.Momento;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

/**
 * Atualização do banco interrompida (AC19): para cada migração, o banco é preparado na versão
 * anterior, com um dado gravado, e um processo à parte o abre como o aplicativo e é derrubado no
 * início, depois da primeira instrução e no fim da migração (antes de confirmá-la). Ao reabrir, a
 * atualização deve terminar sozinha, sem perda do dado, com o banco íntegro, e a cópia preventiva
 * feita antes da atualização deve estar íntegra, na versão anterior.
 *
 * <p>A reabertura costuma ocorrer no mesmo segundo da queda; antes da correção, a segunda cópia
 * preventiva tentava o mesmo nome da primeira e o banco não abria.
 */
class MigracaoInterrompidaTest {
    private static final String LOCAL = "classpath:db/migracao";

    @TempDir
    Path tmp;

    @Test
    @DisplayName("queda no meio de cada migração: reabrir conclui a atualização, sem perda de dados")
    void quedaEmCadaMigracao() throws Exception {
        List<String> versoes = versoes();
        int ultima = Integer.parseInt(versoes.getLast());
        List<String> falhas = new ArrayList<>();
        int quedas = 0;
        for (String v : versoes) {
            for (Momento momento : Momento.values()) {
                String onde = "V" + v + " " + momento;
                Path banco = Files.createDirectory(tmp.resolve("V" + v + "-" + momento)).resolve("gestor-materias.db");
                boolean comDados = !v.equals(versoes.getFirst());
                if (comDados) {
                    preparar(banco, versoes.get(versoes.indexOf(v) - 1));
                }
                try {
                    rodar(banco, v, momento);
                    quedas++;
                    BancoSqlite reaberto = BancoSqlite.abrir(banco);
                    assertEquals(ultima, reaberto.versaoDoEsquema(), "versão do esquema depois de reabrir");
                    BancoSqlite.inspecionar(banco); // integrity_check e chaves estrangeiras
                    try (Connection c = conectar(banco); Statement st = c.createStatement()) {
                        try (ResultSet rs = st.executeQuery(
                                "SELECT count(*) FROM flyway_schema_history WHERE success = 0")) {
                            rs.next();
                            assertEquals(0, rs.getInt(1), "migração registrada como falha");
                        }
                        if (comDados) {
                            try (ResultSet rs = st.executeQuery(
                                    "SELECT maior_atribuido FROM sequencias WHERE exercicio = 2026 AND tipo_id IS NULL")) {
                                assertTrue(rs.next(), "o dado gravado antes da atualização sumiu");
                                assertEquals(7, rs.getInt(1));
                            }
                        }
                    }
                    if (comDados) {
                        conferirCopiaPreventiva(banco, Integer.parseInt(versoes.get(versoes.indexOf(v) - 1)));
                    }
                } catch (AssertionError | RuntimeException e) {
                    falhas.add(onde + ": " + e);
                }
            }
        }
        System.out.println("migrações: " + quedas + " quedas conferidas em " + versoes.size() + " versões");
        if (!falhas.isEmpty()) {
            fail(String.join("\n", falhas));
        }
    }

    /** Versões das migrações do aplicativo, em ordem. */
    private List<String> versoes() throws Exception {
        Path vazio = Files.createDirectory(tmp.resolve("versoes")).resolve("b.db");
        return Arrays.stream(Flyway.configure().dataSource(fonte(vazio)).locations(LOCAL).load().info().all())
                .map(MigrationInfo::getVersion).map(x -> x.getVersion()).toList();
    }

    /** Banco na versão dada, com um contador de numeração gravado (tabela que existe desde a V1). */
    private static void preparar(Path banco, String versao) throws Exception {
        Flyway.configure().dataSource(fonte(banco)).locations(LOCAL).target(versao).load().migrate();
        try (Connection c = conectar(banco); Statement st = c.createStatement()) {
            st.executeUpdate("INSERT INTO sequencias (exercicio, tipo_id, maior_atribuido) VALUES (2026, NULL, 7)");
        }
    }

    private static void conferirCopiaPreventiva(Path banco, int versaoAnterior) throws Exception {
        try (Stream<Path> st = Files.list(banco.getParent().resolve(BancoSqlite.PASTA_ANTES_DA_ATUALIZACAO))) {
            // A queda pode vir depois da cópia: a reabertura faz outra, do mesmo banco, e mantém a primeira.
            List<Path> copias = st.toList();
            assertTrue(!copias.isEmpty() && copias.size() <= 2, "cópias preventivas: " + copias);
            for (Path copia : copias) {
                assertTrue(copia.getFileName().toString().endsWith(".db"), "sobra na pasta das cópias: " + copia);
                assertEquals(versaoAnterior, versaoIntegra(copia), "versão da cópia preventiva");
            }
        }
    }

    /**
     * Versão de um banco íntegro. ({@link BancoSqlite#inspecionar} exige a tabela de documentos,
     * que só existe a partir da V6.)
     */
    private static int versaoIntegra(Path banco) throws Exception {
        try (Connection c = conectar(banco); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("PRAGMA integrity_check")) {
                rs.next();
                assertEquals("ok", rs.getString(1), "integridade de " + banco.getFileName());
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT max(CAST(version AS INTEGER)) FROM flyway_schema_history WHERE success = 1")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static void rodar(Path banco, String versao, Momento momento) throws Exception {
        Process proc = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED",
                "-cp", System.getProperty("java.class.path"),
                MigracaoInterrompida.class.getName(), banco.toString(), versao, momento.name())
                .redirectErrorStream(true).start();
        String saida = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!proc.waitFor(120, TimeUnit.SECONDS)) {
            proc.destroyForcibly();
            fail("o processo não terminou: " + saida);
        }
        if (proc.exitValue() != PontosDeInterrupcao.SAIDA_INTERROMPIDA || !saida.contains("PARADA\tV" + versao)) {
            fail("o processo devia cair na V" + versao + " " + momento + " (saída " + proc.exitValue() + "):\n" + saida);
        }
    }

    private static SQLiteDataSource fonte(Path banco) {
        SQLiteConfig config = new SQLiteConfig();
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        config.enforceForeignKeys(true);
        SQLiteDataSource f = new SQLiteDataSource(config);
        f.setUrl("jdbc:sqlite:" + banco.toAbsolutePath());
        return f;
    }

    private static Connection conectar(Path banco) throws Exception {
        return fonte(banco).getConnection();
    }
}
