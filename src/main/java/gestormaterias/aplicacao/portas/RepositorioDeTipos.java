package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.cadastros.TipoDeMateria;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeTipos {
    Optional<TipoDeMateria> buscar(String id);

    /** Todos os tipos, ordenados por nome. */
    List<TipoDeMateria> listar(boolean incluirInativos);

    /** Outro tipo (diferente de {@code ignorarId}) com o mesmo nome ou sigla, sem diferenciar acentos e caixa. */
    Optional<TipoDeMateria> conflitante(String nome, String sigla, String ignorarId);

    void salvar(TipoDeMateria tipo);
}
