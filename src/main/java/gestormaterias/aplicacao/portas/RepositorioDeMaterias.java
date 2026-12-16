package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.materias.Materia;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeMaterias {
    Optional<Materia> buscar(String id);

    /** Matérias do exercício (protocoladas e canceladas), em ordem de protocolo geral. */
    List<Materia> listar(int exercicio);

    /** Grava a matéria: estado e versões novas. Versões já gravadas nunca são alteradas. */
    void salvar(Materia materia);
}
