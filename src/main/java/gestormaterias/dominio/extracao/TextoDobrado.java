package gestormaterias.dominio.extracao;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Texto "dobrado" para comparação: sem acentos, minúsculas e espaços (inclusive quebras de
 * linha) reduzidos a um só, guardando para cada caractere a posição no texto original. Serve
 * para achar nomes sem diferenciar acentos e maiúsculas e mostrar o trecho original.
 */
final class TextoDobrado {
    final String original;
    final String dobrado;
    private final int[] origem;

    TextoDobrado(String original) {
        this.original = original;
        StringBuilder sb = new StringBuilder(original.length());
        int[] o = new int[original.length() + 1];
        boolean espaco = true; // ignora espaços do começo
        for (int i = 0; i < original.length(); i++) {
            char ch = original.charAt(i);
            if (Character.isWhitespace(ch) || Character.isSpaceChar(ch)) {
                if (!espaco) {
                    o[sb.length()] = i;
                    sb.append(' ');
                    espaco = true;
                }
                continue;
            }
            espaco = false;
            for (char d : dobrar(ch).toCharArray()) {
                o[sb.length()] = i;
                sb.append(d);
            }
        }
        this.dobrado = sb.toString();
        this.origem = java.util.Arrays.copyOf(o, Math.max(1, sb.length()));
    }

    /** Dobra um texto curto (nome, sigla) do mesmo modo. */
    static String dobrar(String s) {
        return new TextoDobrado(s).dobrado.strip();
    }

    private static String dobrar(char ch) {
        String d = Normalizer.normalize(String.valueOf(ch), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return d.toLowerCase(Locale.ROOT);
    }

    /** Primeira ocorrência de {@code alvo} (já dobrado) como palavra inteira, a partir de {@code de}; -1 se não houver. */
    int palavra(String alvo, int de, int ate) {
        if (alvo.isEmpty()) {
            return -1;
        }
        int limite = Math.min(ate, dobrado.length());
        int i = dobrado.indexOf(alvo, de);
        while (i >= 0 && i + alvo.length() <= limite) {
            boolean antes = i == 0 || !Character.isLetterOrDigit(dobrado.charAt(i - 1));
            int fim = i + alvo.length();
            boolean depois = fim >= dobrado.length() || !Character.isLetterOrDigit(dobrado.charAt(fim));
            if (antes && depois) {
                return i;
            }
            i = dobrado.indexOf(alvo, i + 1);
        }
        return -1;
    }

    /** Posição no texto original do caractere dobrado {@code i}. */
    int noOriginal(int i) {
        return origem[Math.max(0, Math.min(i, origem.length - 1))];
    }

    /** Trecho do original em volta da posição dobrada, com espaços reduzidos e reticências. */
    String trecho(int inicio, int tamanho) {
        int a = noOriginal(inicio);
        int b = noOriginal(Math.min(dobrado.length() - 1, inicio + Math.max(1, tamanho) - 1)) + 1;
        int de = Math.max(0, a - 40);
        int ate = Math.min(original.length(), b + 40);
        String t = original.substring(de, ate).replaceAll("\\s+", " ").strip();
        return (de > 0 ? "…" : "") + t + (ate < original.length() ? "…" : "");
    }
}
