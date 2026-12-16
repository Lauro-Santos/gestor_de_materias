package gestormaterias.aplicacao.portas;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Pasta externa de fácil acesso (§5). Os caminhos são relativos à pasta, com "/" como separador;
 * um caminho que escape da pasta é recusado. Falhas de disco saem como
 * {@link java.io.UncheckedIOException}.
 */
public interface ArquivosExternos {

    /**
     * Confere se a pasta pode ser usada: caminho completo, pasta existente e com permissão de
     * gravação.
     *
     * @throws gestormaterias.dominio.ErroDeDominio se não puder
     */
    void exigirPastaUtilizavel(Path raiz);

    /**
     * A pasta existe agora? Uma unidade de rede desconectada ou uma pasta movida não pode ser
     * confundida com arquivos apagados.
     */
    boolean disponivel(Path raiz);

    /** SHA-256 do arquivo, ou vazio se ele não existir. */
    Optional<String> sha256(Path raiz, String caminho);

    /**
     * Copia {@code origem} para o caminho, criando as subpastas, por arquivo temporário e
     * substituição numa só etapa: quem abrir o arquivo nunca vê um PDF pela metade.
     *
     * @throws IllegalStateException se a cópia não tiver o SHA-256 esperado
     */
    void gravar(Path raiz, String caminho, Path origem, String sha256Esperado);

    /** Apaga o arquivo, se existir. */
    void apagar(Path raiz, String caminho);

    /**
     * Renomeia o arquivo para um nome livre ao lado, como {@code PL 001-2026 (arquivo
     * anterior).pdf}, sem apagar nada. Devolve o novo caminho relativo.
     */
    String afastar(Path raiz, String caminho);

    /** Caminho completo, para mostrar ao usuário. */
    Path resolver(Path raiz, String caminho);
}
