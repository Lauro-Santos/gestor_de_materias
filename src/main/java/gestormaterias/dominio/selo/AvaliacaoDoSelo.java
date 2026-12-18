package gestormaterias.dominio.selo;

import java.util.List;
import java.util.Objects;

/**
 * Resultado da validação das assinaturas de um PDF assinado depois de receber o selo (§4).
 *
 * @param aceita o selo pode ser entregue: todas as assinaturas continuam íntegras e a única
 *     alteração é a criação de anotação, permitida pela assinatura
 * @param motivo por que o selo foi recusado (nulo se aceito)
 * @param paginasSobrepostas páginas em que o selo ficaria sobre uma anotação existente, como a
 *     marca visível de uma assinatura; trocar a posição do selo resolve
 */
public record AvaliacaoDoSelo(boolean aceita, String motivo, List<Integer> paginasSobrepostas) {
    public AvaliacaoDoSelo {
        paginasSobrepostas = List.copyOf(paginasSobrepostas);
        if (aceita != (motivo == null)) {
            throw new IllegalArgumentException("motivo só existe para selo recusado");
        }
    }

    public static AvaliacaoDoSelo aceito() {
        return new AvaliacaoDoSelo(true, null, List.of());
    }

    public static AvaliacaoDoSelo recusado(String motivo) {
        return new AvaliacaoDoSelo(false, Objects.requireNonNull(motivo), List.of());
    }

    public static AvaliacaoDoSelo sobreposto(List<Integer> paginas) {
        return new AvaliacaoDoSelo(false, "o selo ficaria sobre uma assinatura visível ou outra anotação", paginas);
    }
}
