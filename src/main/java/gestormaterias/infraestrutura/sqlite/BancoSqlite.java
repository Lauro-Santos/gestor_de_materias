package gestormaterias.infraestrutura.sqlite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.sql.SQLException;
import java.util.Objects;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfoService;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

/**
 * Banco SQLite local do aplicativo.
 *
 * <p>Configuração voltada à durabilidade (documento mestre, §5 e RNF010): WAL com
 * {@code synchronous=FULL}, para que uma transação confirmada sobreviva a queda de energia;
 * chaves estrangeiras ativas; transações {@code IMMEDIATE}, que obtêm o bloqueio de escrita
 * logo no início e evitam que duas operações reservem o mesmo número.
 */
public final class BancoSqlite {
    private static final int ESPERA_BLOQUEIO_MS = 10_000;

    private final SQLiteDataSource fonte;
    private final SQLiteDataSource fonteLeitura;

    private BancoSqlite(SQLiteDataSource fonte, SQLiteDataSource fonteLeitura) {
        this.fonte = fonte;
        this.fonteLeitura = fonteLeitura;
    }

    /** Abre (ou cria) o banco no arquivo e aplica as migrações pendentes. */
    public static BancoSqlite abrir(Path arquivo) {
        Objects.requireNonNull(arquivo, "arquivo");
        try {
            Path pasta = arquivo.toAbsolutePath().getParent();
            if (pasta != null) {
                Files.createDirectories(pasta);
            }
        } catch (java.io.IOException e) {
            throw new ErroDePersistencia("não foi possível criar a pasta do banco", e);
        }
        String url = "jdbc:sqlite:" + arquivo.toAbsolutePath();
        SQLiteDataSource fonte = new SQLiteDataSource(configuracao(SQLiteConfig.TransactionMode.IMMEDIATE, false));
        fonte.setUrl(url);

        Flyway flyway = Flyway.configure()
                .dataSource(fonte)
                .locations("classpath:db/migracao")
                .failOnMissingLocations(true)
                .load();
        MigrationInfoService info = flyway.info();
        if (info.current() != null && info.pending().length > 0) {
            copiarAntesDaAtualizacao(fonte, arquivo.toAbsolutePath(), info.current().getVersion().getVersion());
        }
        flyway.migrate();

        // Leituras: conexão somente leitura e transação adiada. No modo WAL, leitores não
        // bloqueiam gravações nem esperam por elas, e enxergam um retrato consistente do banco.
        SQLiteDataSource fonteLeitura = new SQLiteDataSource(configuracao(SQLiteConfig.TransactionMode.DEFERRED, true));
        fonteLeitura.setUrl(url);
        return new BancoSqlite(fonte, fonteLeitura);
    }

    private static SQLiteConfig configuracao(SQLiteConfig.TransactionMode modo, boolean somenteLeitura) {
        SQLiteConfig config = new SQLiteConfig();
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        config.enforceForeignKeys(true);
        config.setBusyTimeout(ESPERA_BLOQUEIO_MS);
        config.setTransactionMode(modo);
        config.setReadOnly(somenteLeitura);
        return config;
    }

    /** Pasta, ao lado do banco, das cópias feitas antes de cada atualização do esquema. */
    public static final String PASTA_ANTES_DA_ATUALIZACAO = "antes-da-atualizacao";

    /**
     * Cópia preventiva antes de aplicar migrações a um banco existente (§10, backup
     * pré-atualização). Fica no mesmo disco: protege contra uma migração mal sucedida, não contra
     * falha do disco.
     */
    private static void copiarAntesDaAtualizacao(SQLiteDataSource fonte, Path arquivo, String versao) {
        String quando = DateTimeFormatter.ofPattern("uuuu-MM-dd HHmmss").withZone(ZoneOffset.UTC).format(Instant.now());
        Path pasta = arquivo.getParent().resolve(PASTA_ANTES_DA_ATUALIZACAO);
        Path destino = pasta.resolve("gestor-materias v" + versao + " " + quando + " UTC.db");
        try (Connection c = fonte.getConnection()) {
            Files.createDirectories(pasta);
            vacuumInto(c, destino);
        } catch (SQLException | java.io.IOException e) {
            throw new ErroDePersistencia("não foi possível fazer a cópia preventiva antes de atualizar o banco; "
                    + "a atualização não foi aplicada", e);
        }
    }

    /**
     * Retrato consistente do banco num arquivo novo ({@code VACUUM INTO}), feito numa transação
     * de leitura: não bloqueia as gravações e não pega uma gravação pela metade.
     */
    public void retratarPara(Path destino) {
        try (Connection c = conectarLeitura()) {
            vacuumInto(c, destino.toAbsolutePath());
        } catch (SQLException e) {
            throw new ErroDePersistencia("não foi possível copiar o banco", e);
        }
    }

    private static void vacuumInto(Connection c, Path destino) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("VACUUM INTO ?")) {
            ps.setString(1, destino.toString());
            ps.execute();
        }
    }

    /** Versão do esquema do banco em uso (a última migração aplicada). */
    public int versaoDoEsquema() {
        try (Connection c = conectarLeitura()) {
            return versao(c);
        } catch (SQLException e) {
            throw new ErroDePersistencia("não foi possível ler a versão do banco", e);
        }
    }

    /** Resultado da conferência de um arquivo de banco avulso. */
    public record Inspecao(int versao, Map<String, Long> documentos) {
        public Inspecao {
            documentos = Map.copyOf(documentos);
        }
    }

    /**
     * Confere um arquivo de banco avulso (retrato ou banco extraído de backup) sem alterá-lo:
     * {@code integrity_check}, chaves estrangeiras, versão do esquema e PDFs registrados.
     *
     * @throws ErroDePersistencia se o arquivo não for um banco deste aplicativo ou estiver corrompido
     */
    public static Inspecao inspecionar(Path arquivo) {
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);
        try (Connection c = config.createConnection("jdbc:sqlite:" + arquivo.toAbsolutePath());
                Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("PRAGMA integrity_check")) {
                String r = rs.next() ? rs.getString(1) : "sem resposta";
                if (!"ok".equals(r)) {
                    throw new ErroDePersistencia("o banco está corrompido: " + r, null);
                }
            }
            try (ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
                if (rs.next()) {
                    throw new ErroDePersistencia("o banco tem referências quebradas (tabela " + rs.getString(1) + ")",
                            null);
                }
            }
            int versao = versao(c);
            Map<String, Long> docs = new HashMap<>();
            try (ResultSet rs = st.executeQuery("SELECT hash, tamanho FROM documentos")) {
                while (rs.next()) {
                    docs.put(rs.getString(1), rs.getLong(2));
                }
            }
            return new Inspecao(versao, docs);
        } catch (SQLException e) {
            throw new ErroDePersistencia("o arquivo não é um banco válido deste aplicativo", e);
        }
    }

    private static int versao(Connection c) throws SQLException {
        try (Statement st = c.createStatement();
                ResultSet rs = st.executeQuery(
                        "SELECT max(CAST(version AS INTEGER)) FROM flyway_schema_history WHERE success = 1")) {
            int v = rs.next() ? rs.getInt(1) : 0;
            if (v <= 0) {
                throw new SQLException("banco sem versão de esquema");
            }
            return v;
        }
    }

    Connection conectar() throws SQLException {
        return fonte.getConnection();
    }

    Connection conectarLeitura() throws SQLException {
        return fonteLeitura.getConnection();
    }
}
