package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.nio.file.Path;

/** Abre um PDF sem alterá-lo e informa páginas e assinaturas. */
public interface AnalisadorDePdf {

    /** @throws PdfInvalido se o arquivo não puder ser usado */
    AnaliseDePdf analisar(Path arquivo);
}
