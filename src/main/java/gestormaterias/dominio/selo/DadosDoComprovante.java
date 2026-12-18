package gestormaterias.dominio.selo;

import java.util.List;
import java.util.Objects;

/**
 * Conteúdo do comprovante de protocolo de PDF que não recebe selo (§4, APROVADO).
 *
 * @param motivo por que o selo não foi aplicado (pode ser nulo)
 */
public record DadosDoComprovante(String protocoloGeral, String identificacao, String tipo, String dataHora,
        String ementa, List<String> autores, String nomeArquivo, String hashOriginal, int paginas, int assinaturas, String motivo) {
    public DadosDoComprovante {
        Objects.requireNonNull(protocoloGeral);
        Objects.requireNonNull(identificacao);
        Objects.requireNonNull(hashOriginal);
        autores = List.copyOf(autores);
    }
}
