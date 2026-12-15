package gestormaterias.dominio;

import java.text.Normalizer;
import java.util.Locale;

/** Utilidades de texto usadas nas regras de cadastro. */
public final class Textos {
    private Textos() {}

    /** Remove espaços nas pontas e junta espaços repetidos. */
    public static String limpar(String s) {
        return s == null ? null : s.strip().replaceAll("\\s+", " ");
    }

    /**
     * Chave de comparação: sem acentos, minúsculas e espaços normalizados.
     * "José  da Silva" e "JOSE DA SILVA" têm a mesma chave, para impedir cadastros duplicados.
     */
    public static String chave(String s) {
        if (s == null) {
            return null;
        }
        String semAcento = Normalizer.normalize(limpar(s), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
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
