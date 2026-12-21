package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.acervo.FiltroDeLeis;
import gestormaterias.dominio.acervo.Lei;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Acervo local de leis (§9). */
public interface RepositorioDeLeis {
    Optional<Lei> buscar(String id);

    /** Lei com a mesma identidade ({@link gestormaterias.dominio.acervo.DadosDaLei#chave()}). */
    Optional<Lei> porChave(String chave);

    Optional<Lei> porDocumento(String hash);

    /** Inclui ou atualiza, mantendo o índice de palavras na mesma transação. */
    void salvar(Lei lei);

    void excluir(String id);

    /** Todas as leis, para a comparação com as ementas dos Projetos de Lei. */
    List<Lei> todas();

    int contar();

    /**
     * @param trechos por id da lei, trecho do texto do PDF onde as palavras foram achadas
     */
    record Resultado(List<Lei> leis, int total, Map<String, String> trechos) {
        public Resultado {
            leis = List.copyOf(leis);
            trechos = Map.copyOf(trechos);
        }
    }

    /** Das mais novas para as mais antigas (ano e número decrescentes). */
    Resultado pesquisar(FiltroDeLeis filtro, int limite, int deslocamento);
}
