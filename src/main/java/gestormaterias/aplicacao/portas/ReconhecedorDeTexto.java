package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.documentos.PaginaReconhecida;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** OCR: reconhece o texto de páginas digitalizadas de um PDF, no próprio computador (§3, §11). */
public interface ReconhecedorDeTexto {

    /** Vazio se o OCR pode ser usado neste computador; senão, o motivo. */
    Optional<String> indisponivel();

    /**
     * Reconhece o texto das páginas pedidas.
     *
     * @param paginas números das páginas, a partir de 1
     * @throws PdfInvalido se o PDF não puder ser aberto ou o OCR falhar
     */
    List<PaginaReconhecida> reconhecer(Path pdf, List<Integer> paginas);

    /** Sem OCR (testes e instalações em que ele não existe). */
    ReconhecedorDeTexto AUSENTE = new ReconhecedorDeTexto() {
        @Override
        public Optional<String> indisponivel() {
            return Optional.of("o OCR não foi configurado nesta instalação");
        }

        @Override
        public List<PaginaReconhecida> reconhecer(Path pdf, List<Integer> paginas) {
            throw new PdfInvalido("o OCR não foi configurado nesta instalação");
        }
    };
}
