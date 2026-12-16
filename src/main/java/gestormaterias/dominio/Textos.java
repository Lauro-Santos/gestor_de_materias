package gestormaterias.dominio;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Utilidades de texto usadas nas regras de cadastro. */
public final class Textos {
    /** Caracteres invisíveis de formatação (espaço de largura zero, hífen opcional, BOM etc.). */
    private static final Pattern INVISIVEIS = Pattern.compile("\\p{Cf}+");
    /** Qualquer espaço Unicode, inclusive o não separável que vem de Word e PDF. */
    private static final Pattern ESPACOS = Pattern.compile("[\\p{Z}\\s]+");

    private Textos() {}

    /**
     * Remove caracteres invisíveis, troca qualquer tipo de espaço por um espaço comum, junta
     * espaços repetidos e tira os das pontas.
     */
    public static String limpar(String s) {
        if (s == null) {
            return null;
        }
        String semInvisiveis = INVISIVEIS.matcher(s).replaceAll("");
        return ESPACOS.matcher(semInvisiveis).replaceAll(" ").strip();
    }

    /**
     * Chave de comparação: sem acentos, minúsculas e espaços normalizados.
     * "José  da Silva" e "JOSE DA SILVA" têm a mesma chave, para impedir cadastros duplicados.
     * A decomposição de compatibilidade (NFKD) também iguala variantes como "1º" e "1o".
     */
    public static String chave(String s) {
        if (s == null) {
            return null;
        }
        String semAcento = Normalizer.normalize(limpar(s), Normalizer.Form.NFKD).replaceAll("\\p{M}+", "");
        return semAcento.toLowerCase(Locale.ROOT);
    }

    /** Exige texto não vazio, com tamanho máximo, e o devolve limpo. */
    public static String exigir(String s, String campo, int maximo) {
        String limpo = limpar(s);
        if (limpo == null || limpo.isEmpty()) {
            throw new ErroDeDominio(campo + " é obrigatório");
        }
        if (limpo.length() > maximo) {
            throw new ErroDeDominio(campo + " deve ter no máximo " + maximo + " caracteres");
        }
        return limpo;
    }

    /** Texto opcional: vazio vira {@code null}. */
    public static String opcional(String s, String campo, int maximo) {
        String limpo = limpar(s);
        if (limpo == null || limpo.isEmpty()) {
            return null;
        }
        return exigir(limpo, campo, maximo);
    }
}
