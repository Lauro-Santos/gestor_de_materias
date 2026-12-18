package gestormaterias.interrupcao;

import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import java.nio.file.Path;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;

/**
 * Processo à parte que abre o banco, como o aplicativo, e é derrubado no meio da atualização do
 * esquema (AC19). Argumentos: arquivo do banco, versão da migração e momento da queda.
 */
public final class MigracaoInterrompida {
    /** Momentos de queda dentro de uma migração. */
    enum Momento {
        /** Antes da primeira instrução (a migração anterior já confirmada). */
        INICIO(Event.BEFORE_EACH_MIGRATE),
        /** Depois da primeira instrução da migração. */
        PRIMEIRA_INSTRUCAO(Event.AFTER_EACH_MIGRATE_STATEMENT),
        /** Depois da última instrução, antes de a migração ser confirmada. */
        FIM(Event.AFTER_EACH_MIGRATE);

        final Event evento;

        Momento(Event evento) {
            this.evento = evento;
        }
    }

    private MigracaoInterrompida() {}

    public static void main(String[] args) {
        Path banco = Path.of(args[0]);
        String versao = args[1];
        Momento momento = Momento.valueOf(args[2]);
        BancoSqlite.abrir(banco, new Callback() {
            @Override
            public boolean supports(Event evento, Context contexto) {
                return evento == momento.evento;
            }

            @Override
            public boolean canHandleInTransaction(Event evento, Context contexto) {
                return true;
            }

            @Override
            public void handle(Event evento, Context contexto) {
                MigrationInfo m = contexto.getMigrationInfo();
                if (m != null && m.getVersion() != null && m.getVersion().getVersion().equals(versao)) {
                    System.out.println("PARADA\tV" + versao + "\t" + momento);
                    System.out.flush();
                    Runtime.getRuntime().halt(PontosDeInterrupcao.SAIDA_INTERROMPIDA);
                }
            }

            @Override
            public String getCallbackName() {
                return "interrupcao";
            }
        });
        System.out.println("CONCLUIDA");
        System.exit(0);
    }
}
