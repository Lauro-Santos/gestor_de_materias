package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.DadosDoComprovante;
import java.nio.file.Path;
import java.util.List;

/** Gera o PDF protocolado (com selo) ou o comprovante separado (§4). */
public interface GeradorDeSelo {

    /**
     * Grava em {@code destino} o original com o selo em todas as páginas, por gravação
     * incremental (o original fica intacto dentro do novo arquivo), e confere o resultado.
     * Sempre parte do original: nunca aplica selo sobre selo.
     *
     * @throws ErroDeDominio se o selo não couber em alguma página
     */
    void selar(Path original, Path destino, ConfiguracaoDoSelo configuracao, ConteudoDoSelo conteudo);

    /** Páginas (a partir de 1) com conteúdo visível na área exata do selo. Não altera o PDF. */
    List<Integer> paginasSobrepostas(Path original, ConfiguracaoDoSelo configuracao, ConteudoDoSelo conteudo);

    /** Grava em {@code destino} o comprovante de protocolo, de uma página. */
    void comprovante(Path destino, DadosDoComprovante dados, boolean previa);
}
