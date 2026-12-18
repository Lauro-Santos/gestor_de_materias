package gestormaterias.dominio.semelhanca;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Junta as notas dos métodos disponíveis numa nota final de 0 a 100: média ponderada pelos pesos
 * de cada método. Método sem peso informado vale 1. REFERÊNCIA: pesos iguais até haver ementas
 * reais para calibrar; com um método só, a nota final é a dele.
 */
public record CombinacaoDeNotas(Map<String, Double> pesos) {
    public static final CombinacaoDeNotas PESOS_IGUAIS = new CombinacaoDeNotas(Map.of());

    public CombinacaoDeNotas {
        pesos = Map.copyOf(pesos);
        pesos.forEach((k, v) -> {
            if (!(v > 0)) {
                throw new IllegalArgumentException("peso do método " + k + " deve ser positivo");
            }
        });
    }

    /** @param notas de 0 a 1, por id do método */
    public int combinar(Map<String, Double> notas) {
        if (notas.isEmpty()) {
            throw new IllegalArgumentException("nenhuma nota para combinar");
        }
        double soma = 0;
        double pesoTotal = 0;
        for (Map.Entry<String, Double> e : notas.entrySet()) {
            double p = pesos.getOrDefault(e.getKey(), 1.0);
            soma += p * e.getValue();
            pesoTotal += p;
        }
        return (int) Math.round(100 * soma / pesoTotal);
    }

    /** Notas de 0 a 100, para mostrar. */
    public static Map<String, Integer> emPorcento(Map<String, Double> notas) {
        Map<String, Integer> m = new LinkedHashMap<>();
        notas.forEach((k, v) -> m.put(k, (int) Math.round(100 * v)));
        return m;
    }
}
