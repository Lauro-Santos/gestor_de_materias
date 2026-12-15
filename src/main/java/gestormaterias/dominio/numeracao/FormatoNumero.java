package gestormaterias.dominio.numeracao;

/**
 * Formato oficial número/ano, com sigla do tipo quando aplicável (documento mestre, §2).
 *
 * <p>A quantidade de dígitos é REFERÊNCIA: o exemplo do documento mestre usa {@code PL 001-2026};
 * o valor deve virar configuração institucional.
 */
public final class FormatoNumero {
    public static final int DIGITOS_PADRAO = 3;

    private FormatoNumero() {}

    public static String formatar(int numero, int exercicio, String sigla) {
        return formatar(numero, exercicio, sigla, DIGITOS_PADRAO);
    }

    public static String formatar(int numero, int exercicio, String sigla, int digitos) {
        if (numero < 1) {
            throw new IllegalArgumentException("número deve ser positivo");
        }
        if (digitos < 1) {
            throw new IllegalArgumentException("dígitos deve ser positivo");
        }
        String base = String.format("%0" + digitos + "d/%d", numero, exercicio);
        return sigla == null || sigla.isBlank() ? base : sigla.strip() + " " + base;
    }
}
