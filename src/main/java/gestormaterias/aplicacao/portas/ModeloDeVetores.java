package gestormaterias.aplicacao.portas;

import java.util.ArrayList;
import java.util.List;

/**
 * Modelo de IA de contexto rodando no próprio computador (§8, §15: ONNX Runtime, modelo candidato
 * paraphrase-multilingual-MiniLM-L12-v2): transforma um texto num vetor, e textos de sentido
 * parecido ficam com vetores próximos. Nenhum texto sai do computador.
 *
 * <p>Ainda não há adaptador: quando houver, basta entregá-lo à montagem dos serviços para a
 * comparação semântica entrar junto com a comparação por palavras.
 */
public interface ModeloDeVetores {
    /**
     * Nome e versão do modelo (ex.: "paraphrase-multilingual-MiniLM-L12-v2@onnx-1"). Os vetores
     * guardados são separados por este id: trocar de modelo nunca mistura vetores.
     */
    String id();

    float[] vetor(String texto);

    /** Vários de uma vez (o adaptador pode processar em lote). */
    default List<float[]> vetores(List<String> textos) {
        List<float[]> v = new ArrayList<>(textos.size());
        textos.forEach(t -> v.add(vetor(t)));
        return v;
    }
}
