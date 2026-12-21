package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.documentos.TextoDoPdf;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Texto dos PDFs guardados, para a pesquisa documental (§11). */
public interface RepositorioDeTextos {

    /** Situação da leitura do PDF, sem o texto (o campo {@code texto} vem vazio). */
    Optional<TextoDoPdf> situacao(String documento);

    /** Texto guardado do PDF (vazio se não lido ou sem texto). */
    Optional<String> texto(String documento);

    /** Grava o resultado da leitura, substituindo o anterior, e atualiza o índice textual. */
    void registrar(TextoDoPdf texto);

    /**
     * PDFs originais (de qualquer versão de matéria e dos rascunhos abertos) ainda não lidos pela
     * versão atual do leitor.
     */
    List<String> pendentes(int limite);

    int contarPendentes();

    /**
     * PDFs originais (como em {@link #pendentes}) já lidos, com páginas sem texto, em que o OCR na
     * versão atual ainda não foi tentado.
     */
    List<String> aguardandoOcr(int limite);

    int contarAguardandoOcr();

    /**
     * Matérias protocoladas (não canceladas) pela situação do texto do PDF original vigente.
     * PDFs ainda não lidos não entram.
     */
    Map<TextoDoPdf.Situacao, Integer> resumo();
}
