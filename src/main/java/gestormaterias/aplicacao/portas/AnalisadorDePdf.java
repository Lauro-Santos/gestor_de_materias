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
}
