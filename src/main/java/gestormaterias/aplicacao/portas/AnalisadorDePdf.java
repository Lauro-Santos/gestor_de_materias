package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.nio.file.Path;
import java.util.List;

/** Abre um PDF sem alterá-lo e informa páginas e assinaturas. */
public interface AnalisadorDePdf {

    /** @throws PdfInvalido se o arquivo não puder ser usado */
    AnaliseDePdf analisar(Path arquivo);

    /**
     * Texto de cada página, na ordem, como o PDF o traz (sem OCR: página digitalizada vem vazia).
     *
     * @throws PdfInvalido se o texto não puder ser lido
     */
    List<String> textoPorPagina(Path arquivo);

    /**
     * Imagem de uma página como ela aparece na tela (área visível e rotação da página), para a
     * pessoa posicionar o selo. As medidas são as mesmas que o gerador do selo usa.
     *
     * @param pagina a partir de 1
     * @param pontosPorPolegada resolução da imagem
     * @throws PdfInvalido se a página não puder ser desenhada
     */
    ImagemDePagina desenharPagina(Path arquivo, int pagina, float pontosPorPolegada);

    /** Imagem PNG da página e o tamanho dela na tela, em milímetros. */
    record ImagemDePagina(byte[] png, double larguraMm, double alturaMm) {
        public ImagemDePagina {
            png = png.clone();
        }

        @Override
        public byte[] png() {
            return png.clone();
        }
    }
}
