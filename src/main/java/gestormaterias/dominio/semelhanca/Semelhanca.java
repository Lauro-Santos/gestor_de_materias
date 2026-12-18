package gestormaterias.dominio.semelhanca;

import java.util.List;
import java.util.Map;

/**
 * Matéria com ementa semelhante à analisada (§8): um alerta para a pessoa conferir, não uma
 * decisão. A nota é um escore de 0 a 100, não uma probabilidade.
 *
 * @param notasPorMetodo de 0 a 100, por descrição do método (ex.: "por palavras" → 82)
 * @param emComum o que os métodos apontaram em comum (palavras, para o método por palavras)
 */
public record Semelhanca(String materiaId, String identificacao, String protocoloGeral, String tipo, String ementa,
        int nota, Map<String, Integer> notasPorMetodo, List<String> emComum) {
    public Semelhanca {
        notasPorMetodo = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(notasPorMetodo));
        emComum = List.copyOf(emComum);
    }

    /** Para a auditoria: "PL 001/2026 (82)". */
    public String resumo() {
        return identificacao + " (" + nota + ")";
    }
}
