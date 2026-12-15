package gestormaterias.dominio.numeracao;

import java.util.Optional;

/**
 * Escopo de numeração: protocolo geral do exercício ({@code tipoId == null})
 * ou sequência de um tipo de matéria no exercício.
 */
public record Escopo(int exercicio, String tipoId) {

    public Escopo {
        if (exercicio < 1900 || exercicio > 9999) {
            throw new IllegalArgumentException("exercício inválido: " + exercicio);
        }
        if (tipoId != null && tipoId.isBlank()) {
            throw new IllegalArgumentException("tipoId vazio; use Escopo.geral para o protocolo geral");
        }
    }

    public static Escopo geral(int exercicio) {
        return new Escopo(exercicio, null);
    }

    public static Escopo materia(int exercicio, String tipoId) {
        if (tipoId == null) {
            throw new IllegalArgumentException("tipoId obrigatório");
        }
        return new Escopo(exercicio, tipoId);
    }

    public boolean geral() {
        return tipoId == null;
    }

    public Optional<String> tipo() {
        return Optional.ofNullable(tipoId);
    }

    @Override
    public String toString() {
        return geral() ? "geral/" + exercicio : tipoId + "/" + exercicio;
    }
}
