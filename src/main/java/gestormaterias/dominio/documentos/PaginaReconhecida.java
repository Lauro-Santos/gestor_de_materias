package gestormaterias.dominio.documentos;

import java.util.Objects;

/**
 * Texto de uma página reconhecido por OCR.
 *
 * @param pagina número da página, a partir de 1
 * @param confianca confiança média do reconhecimento informada pelo OCR, de 0 a 100 (não é
 *     probabilidade de acerto; serve para comparar páginas e apontar digitalizações ruins)
 */
public record PaginaReconhecida(int pagina, String texto, int confianca) {
    public PaginaReconhecida {
        Objects.requireNonNull(texto);
        if (pagina < 1 || confianca < 0 || confianca > 100) {
            throw new IllegalArgumentException("página reconhecida inválida");
        }
    }
}
