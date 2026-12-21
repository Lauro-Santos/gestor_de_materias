package gestormaterias.aplicacao.portas;

import java.util.function.Function;

/**
 * Executa um trabalho numa transação única: ou tudo é gravado, ou nada é.
 *
 * <p>Se o trabalho lançar exceção, a transação é desfeita e a exceção é propagada.
 */
public interface UnidadeDeTrabalho {

    <T> T executar(Function<Repositorios, T> trabalho);

    /**
     * Executa uma consulta numa transação somente leitura. Não espera por gravações em curso;
     * qualquer tentativa de gravar falha.
     */
    <T> T ler(Function<Repositorios, T> consulta);

    /** Repositórios vinculados à transação em curso. */
    interface Repositorios {
        RepositorioDeSequencias sequencias();

        RepositorioDeTipos tipos();

        RepositorioDeAutores autores();

        RepositorioDeMaterias materias();

        RepositorioDeUsuarios usuarios();

        RepositorioDeAuditoria auditoria();

        RepositorioDeDocumentos documentos();

        RepositorioDeRascunhos rascunhos();

        RepositorioDeConfiguracoes configuracoes();

        RepositorioDeCopiasExternas copiasExternas();

        RepositorioDeInstituicao instituicao();

        RepositorioDePesquisa pesquisa();

        RepositorioDeBackups backups();

        RepositorioDeRelatorios relatorios();

        RepositorioDeVetores vetores();

        RepositorioDeTextos textos();

        RepositorioDeRecuperacao recuperacao();

        RepositorioDeLeis leis();
    }
}
