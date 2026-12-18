package gestormaterias.dominio.semelhanca;

import java.util.List;

/**
 * Ementa pronta para comparar: palavras com conteúdo, sem as fórmulas de toda ementa nem as
 * palavras sem conteúdo ("de", "a", "para").
 *
 * @param termos na ordem do texto
 * @param paraModelo texto corrido sem as fórmulas, para métodos que leem a frase inteira (modelo
 *     de IA de contexto)
 */
public record TextoPreparado(List<Termo> termos, String paraModelo) {
    public TextoPreparado {
        termos = List.copyOf(termos);
    }

    /**
     * @param palavra como está no texto, em minúsculas (para mostrar ao usuário)
     * @param semAcento a palavra sem acentos (para os trigramas)
     * @param raiz raiz sem acentos (para a comparação por palavras)
     */
    public record Termo(String palavra, String semAcento, String raiz) {}
}
