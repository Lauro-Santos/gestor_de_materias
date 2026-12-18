package gestormaterias.dominio.semelhanca;

/**
 * Reduz uma palavra à sua raiz, para que "denominação", "denomina" e "denominar" contem como a
 * mesma palavra. Recebe a palavra em minúsculas, com acentos.
 */
@FunctionalInterface
public interface Radical {
    String raiz(String palavra);

    /** Sem redução: a palavra fica como está (testes e comparação literal). */
    Radical NENHUM = p -> p;
}
