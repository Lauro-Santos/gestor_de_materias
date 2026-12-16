package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.identidade.Usuario;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeUsuarios {
    Optional<Usuario> buscar(String id);

    /** Sem diferenciar acentos e maiúsculas. */
    Optional<Usuario> porLogin(String login);

    /** Todos, ordenados por nome. */
    List<Usuario> listar();

    boolean existeAlgum();

    int administradoresAtivos();

    void salvar(Usuario usuario);
}
