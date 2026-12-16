package gestormaterias.aplicacao.numeracao;

import gestormaterias.dominio.numeracao.Escopo;
import java.time.Instant;

/** Números reservados para uma matéria: protocolo geral e sequência do tipo. */
public record ReservaDeNumeros(
        String materiaId,
        Escopo escopoGeral,
        String atribuicaoGeralId,
        int numeroGeral,
        Escopo escopoMateria,
        String atribuicaoMateriaId,
        int numeroMateria,
        Instant reservadaEm) {}
