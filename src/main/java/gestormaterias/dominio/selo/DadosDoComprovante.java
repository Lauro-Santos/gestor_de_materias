package gestormaterias.dominio.selo;

import java.util.List;
import java.util.Objects;

/**
 * Conteúdo do comprovante de protocolo de PDF que não recebe selo (§4, APROVADO).
 *
 * @param instituicao linhas do cabeçalho com os dados da Câmara (pode ser vazia)
 * @param motivo por que o selo não foi aplicado (pode ser nulo)
 */
public record DadosDoComprovante(List<String> instituicao, String protocoloGeral, String identificacao, String tipo, String dataHora,
        String ementa, List<String> autores, String nomeArquivo, String hashOriginal, int paginas, int assinaturas, String motivo) {
    public DadosDoComprovante {
        Objects.requireNonNull(protocoloGeral);
        Objects.requireNonNull(identificacao);
        Objects.requireNonNull(hashOriginal);
        autores = List.copyOf(autores);
        instituicao = List.copyOf(Objects.requireNonNullElse(instituicao, List.of()));
    }
}
