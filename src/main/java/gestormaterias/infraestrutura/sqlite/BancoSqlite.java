package gestormaterias.infraestrutura.sqlite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import org.flywaydb.core.Flyway;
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

        Flyway.configure()
                .dataSource(fonte)
                .locations("classpath:db/migracao")
                .failOnMissingLocations(true)
                .load()
                .migrate();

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

    Connection conectar() throws SQLException {
        return fonte.getConnection();
    }

    Connection conectarLeitura() throws SQLException {
        return fonteLeitura.getConnection();
    }
}
