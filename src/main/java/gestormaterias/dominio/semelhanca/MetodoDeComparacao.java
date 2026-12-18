package gestormaterias.dominio.semelhanca;

import java.util.List;

/**
 * Um jeito de medir a semelhança entre ementas (§8). Hoje há a comparação por palavras
 * ({@link ComparacaoLexica}); um modelo de IA de contexto rodando no computador (semântica) entra
 * como outro método, sem mudar o resto: as notas de todos são combinadas por
 * {@link CombinacaoDeNotas}.
 *
 * <p>As notas são escores de 0 a 1, não probabilidades (§8); cada método precisa ser calibrado
 * com ementas reais.
 */
public interface MetodoDeComparacao {
    /** Identificador estável, gravado na auditoria e usado nos pesos (ex.: "lexico"). */
    String id();

    /** Nome para a tela (ex.: "por palavras"). */
    String descricao();

    /** Nota entre a ementa e cada candidata, na mesma ordem das candidatas. */
    List<Nota> comparar(String ementa, List<String> candidatas);

    /**
     * @param valor de 0 (nada em comum) a 1 (iguais)
     * @param emComum o que explica a nota, para a pessoa conferir (ex.: palavras em comum); pode
     *     ser vazio
     */
    record Nota(double valor, List<String> emComum) {
        public Nota {
            if (!(valor >= 0 && valor <= 1)) {
                throw new IllegalArgumentException("nota fora de 0..1: " + valor);
            }
            emComum = List.copyOf(emComum);
        }
    }
}
