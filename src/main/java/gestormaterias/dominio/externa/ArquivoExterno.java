package gestormaterias.dominio.externa;

import java.time.Instant;
import java.util.Objects;

/**
 * Arquivo que o sistema gravou na pasta externa. Só arquivos registrados aqui, e com o mesmo
 * conteúdo, podem ser substituídos ou apagados pelo sistema.
 *
 * @param caminho caminho relativo à pasta externa, com "/" como separador
 */
public record ArquivoExterno(String caminho, String materiaId, String sha256, Instant gravadoEm) {
    public ArquivoExterno {
        Objects.requireNonNull(caminho, "caminho");
        Objects.requireNonNull(materiaId, "materiaId");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(gravadoEm, "gravadoEm");
    }
}
