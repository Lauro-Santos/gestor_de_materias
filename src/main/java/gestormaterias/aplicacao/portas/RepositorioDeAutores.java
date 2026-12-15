package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.cadastros.Autor;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeAutores {
    Optional<Autor> buscar(String id);

    /** Autores do exercício, ordenados por nome. */
    List<Autor> listar(int exercicio, boolean incluirInativos);

    /** Outro autor do mesmo exercício com o mesmo nome, sem diferenciar acentos e caixa. */
    Optional<Autor> homonimo(int exercicio, String nome, String ignorarId);

    void salvar(Autor autor);
}
