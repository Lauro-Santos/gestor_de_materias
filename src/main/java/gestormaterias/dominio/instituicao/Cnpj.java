package gestormaterias.dominio.instituicao;

import gestormaterias.dominio.ErroDeDominio;
import java.util.Locale;

/**
 * CNPJ da instituição, conferido pelos dígitos verificadores (módulo 11). Aceita também o formato
 * alfanumérico da Receita Federal (IN RFB 2.229/2024): as 12 primeiras posições podem ter letras
 * maiúsculas, cada caractere vale o seu código ASCII menos 48, e os dois dígitos verificadores
 * continuam numéricos. Para um CNPJ só de números, a regra é a tradicional.
 */
public final class Cnpj {
    private static final int[] PESOS_1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] PESOS_2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    private Cnpj() {}

    /** Devolve o CNPJ formatado ("00.000.000/0000-00"), ou recusa se for inválido. */
    public static String validar(String texto) {
        String s = texto == null ? "" : texto.replaceAll("[\\s./-]", "").toUpperCase(Locale.ROOT);
        if (!s.matches("[0-9A-Z]{12}[0-9]{2}")) {
            throw new ErroDeDominio("CNPJ inválido: informe 14 caracteres (12 letras ou números e 2 dígitos)");
        }
        if (s.chars().allMatch(c -> c == s.charAt(0))) {
            throw new ErroDeDominio("CNPJ inválido");
        }
        int dv1 = digito(s, PESOS_1);
        int dv2 = digito(s, PESOS_2);
        if (s.charAt(12) - '0' != dv1 || s.charAt(13) - '0' != dv2) {
            throw new ErroDeDominio("CNPJ inválido: os dígitos verificadores não conferem");
        }
        return s.substring(0, 2) + "." + s.substring(2, 5) + "." + s.substring(5, 8) + "/" + s.substring(8, 12)
                + "-" + s.substring(12);
    }

    /** Dígito verificador calculado sobre as primeiras {@code pesos.length} posições. */
    static int digito(String s, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) {
            soma += (s.charAt(i) - '0') * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
