package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.materias.Materia;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeMaterias {
    Optional<Materia> buscar(String id);

    /** Matérias do exercício (protocoladas e canceladas), em ordem de protocolo geral. */
    List<Materia> listar(int exercicio);

    /**
     * Matéria protocolada (não cancelada) cuja versão vigente tem este PDF original (§8).
     * Há no máximo uma.
     */
    Optional<Materia> vigenteComDocumento(String hash);

    /** Matérias com estes ids, na mesma ordem; ids inexistentes são ignorados. */
    List<Materia> buscarVarios(List<String> ids);

    /** Grava a matéria: estado e versões novas. Versões já gravadas nunca são alteradas. */
    void salvar(Materia materia);
}
