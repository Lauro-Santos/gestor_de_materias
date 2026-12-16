package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.documentos.PdfInvalido;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Guarda interna de PDFs, endereçada pelo SHA-256 do conteúdo (§5). Um arquivo guardado nunca
 * é alterado; o mesmo conteúdo é guardado uma única vez.
 *
 * <p>Recebimento em duas etapas, para que o arquivo analisado seja exatamente o guardado,
 * mesmo que o original seja alterado na pasta do usuário durante a importação:
 * {@link #receber} copia para uma área temporária interna e calcula o hash;
 * {@link #promover} torna a cópia definitiva por renomeação atômica. A promoção acontece antes
 * da transação que registra o documento no banco: se a transação falhar, sobra apenas um
 * arquivo sem referência, nunca uma referência sem arquivo.
 */
public interface ArmazemDeDocumentos {

    /**
     * Copia o arquivo para a área temporária interna, calculando o hash.
     *
     * @throws PdfInvalido se o arquivo não existir, estiver vazio ou passar do tamanho máximo
     */
    Recebido receber(Path origem);

    /** Torna o arquivo recebido definitivo. Se o conteúdo já estava guardado, só apaga a cópia. */
    void promover(Recebido recebido);

    /** Caminho novo e vazio na área temporária, para gerar um arquivo (PDF com selo, comprovante). */
    Path novoTemporario();

    /** Calcula o hash de um arquivo gerado na área temporária e o grava no disco, para promovê-lo. */
    Recebido adotar(Path temporario);

    /** Arquivo de prévia (não oficial), sobrescrito a cada nova prévia. */
    Path previa(String nome);

    /** Apaga a cópia temporária, se ainda existir. Nunca falha. */
    void descartar(Recebido recebido);

    /** Caminho do arquivo guardado (somente leitura). */
    Path caminho(String hash);

    /**
     * Confere se o arquivo guardado existe e se o conteúdo ainda corresponde ao hash.
     *
     * @throws IllegalStateException se estiver ausente ou alterado
     */
    void conferir(String hash);

    /** Apaga cópias temporárias que sobraram de uma falha anterior. Devolve quantas apagou. */
    int limparTemporarios();

    record Recebido(String hash, long tamanho, Path temporario) {
        public Recebido {
            Objects.requireNonNull(hash);
            Objects.requireNonNull(temporario);
        }
    }
}
