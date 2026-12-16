package gestormaterias.infraestrutura.sqlite;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON mínimo para os detalhes da auditoria: um objeto plano de textos (ou {@code null}),
 * preservando a ordem dos campos. Evita uma dependência só para isso.
 */
final class JsonPlano {
    private JsonPlano() {}

    static String escrever(Map<String, String> mapa) {
        if (mapa == null || mapa.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder("{");
        boolean primeiro = true;
        for (Map.Entry<String, String> e : mapa.entrySet()) {
            if (!primeiro) {
                sb.append(',');
            }
            primeiro = false;
            texto(sb, e.getKey());
            sb.append(':');
            if (e.getValue() == null) {
                sb.append("null");
            } else {
                texto(sb, e.getValue());
            }
        }
        return sb.append('}').toString();
    }

    private static void texto(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    static Map<String, String> ler(String json) {
        Map<String, String> m = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return m;
        }
        Leitor l = new Leitor(json);
        l.espacos();
        l.esperar('{');
        l.espacos();
        if (l.olhar() == '}') {
            l.pos++;
            return m;
        }
        while (true) {
            l.espacos();
            String chave = l.texto();
            l.espacos();
            l.esperar(':');
            l.espacos();
            String valor;
            if (json.startsWith("null", l.pos)) {
                l.pos += 4;
                valor = null;
            } else {
                valor = l.texto();
            }
            m.put(chave, valor);
            l.espacos();
            char c = l.proximo();
            if (c == '}') {
                break;
            }
            if (c != ',') {
                throw new IllegalArgumentException("JSON inválido na posição " + (l.pos - 1));
            }
        }
        return m;
    }

    private static final class Leitor {
        private final String s;
        private int pos;

        Leitor(String s) {
            this.s = s;
        }

        char olhar() {
            if (pos >= s.length()) {
                throw new IllegalArgumentException("JSON incompleto");
            }
            return s.charAt(pos);
        }

        char proximo() {
            char c = olhar();
            pos++;
            return c;
        }

        void esperar(char c) {
            if (proximo() != c) {
                throw new IllegalArgumentException("esperado '" + c + "' na posição " + (pos - 1));
            }
        }

        void espacos() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
                pos++;
            }
        }

        String texto() {
            esperar('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = proximo();
                if (c == '"') {
                    return sb.toString();
                }
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                char e = proximo();
                switch (e) {
                    case '"', '\\', '/' -> sb.append(e);
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (pos + 4 > s.length()) {
                            throw new IllegalArgumentException("JSON incompleto");
                        }
                        sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        pos += 4;
                    }
                    default -> throw new IllegalArgumentException("escape inválido: \\" + e);
                }
            }
        }
    }
}
