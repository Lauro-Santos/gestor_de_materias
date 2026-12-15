package gestormaterias.aplicacao.portas;

import java.util.function.Function;

/**
 * Executa um trabalho numa transação única: ou tudo é gravado, ou nada é.
 *
 * <p>Se o trabalho lançar exceção, a transação é desfeita e a exceção é propagada.
 */
public interface UnidadeDeTrabalho {

    <T> T executar(Function<Repositorios, T> trabalho);

    /** Repositórios vinculados à transação em curso. */
    interface Repositorios {
        RepositorioDeSequencias sequencias();

        RepositorioDeTipos tipos();

        RepositorioDeAutores autores();
    }
}
