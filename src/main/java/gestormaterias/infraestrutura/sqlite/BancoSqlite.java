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

    private BancoSqlite(SQLiteDataSource fonte) {
        this.fonte = fonte;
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
        SQLiteConfig config = new SQLiteConfig();
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        config.enforceForeignKeys(true);
        config.setBusyTimeout(ESPERA_BLOQUEIO_MS);
        config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);

        SQLiteDataSource fonte = new SQLiteDataSource(config);
        fonte.setUrl("jdbc:sqlite:" + arquivo.toAbsolutePath());

        Flyway.configure()
                .dataSource(fonte)
                .locations("classpath:db/migracao")
                .failOnMissingLocations(true)
                .load()
                .migrate();
        return new BancoSqlite(fonte);
    }

    Connection conectar() throws SQLException {
        return fonte.getConnection();
    }
}
