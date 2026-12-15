package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeSequencias;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Function;

/** Uma conexão e uma transação por unidade de trabalho. */
public final class UnidadeDeTrabalhoSqlite implements UnidadeDeTrabalho {
    private final BancoSqlite banco;

    public UnidadeDeTrabalhoSqlite(BancoSqlite banco) {
        this.banco = Objects.requireNonNull(banco);
    }

    @Override
    public <T> T executar(Function<Repositorios, T> trabalho) {
        try (Connection c = banco.conectar()) {
            c.setAutoCommit(false);
            try {
                RepositorioDeSequencias sequencias = new RepositorioDeSequenciasSqlite(c);
                T resultado = trabalho.apply(() -> sequencias);
                c.commit();
                return resultado;
            } catch (RuntimeException | Error e) {
                desfazer(c, e);
                throw e;
            } catch (SQLException e) {
                desfazer(c, e);
                throw new ErroDePersistencia("falha ao confirmar a transação", e);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha de acesso ao banco", e);
        }
    }

    private static void desfazer(Connection c, Throwable causa) {
        try {
            c.rollback();
        } catch (SQLException e) {
            causa.addSuppressed(e);
        }
    }
}
