package gestormaterias.dominio.semelhanca;

import java.util.List;
import java.util.Map;

/**
 * Lei do acervo com ementa semelhante à de um Projeto de Lei (§8, exceção dos Projetos de Lei;
 * AC06). É uma LEI, não uma matéria: o alerta mostra a situação informada e a fonte do registro,
 * e a decisão é sempre de quem protocola. A nota é um escore de 0 a 100, não uma probabilidade.
 */
public record LeiSemelhante(String leiId, String identificacao, String jurisdicao, String situacao, String fonte,
        String ementa, int nota, Map<String, Integer> notasPorMetodo, List<String> emComum) {
    public LeiSemelhante {
        notasPorMetodo = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(notasPorMetodo));
        emComum = List.copyOf(emComum);
    }

    /** Para a auditoria: "Lei Ordinária nº 12/2020 (82)". */
    public String resumo() {
        return identificacao + " (" + nota + ")";
    }
}
