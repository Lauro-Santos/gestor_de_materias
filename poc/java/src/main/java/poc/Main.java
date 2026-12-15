package poc;

import java.io.File;

/** Uso: selar <entrada> <saida> | validar <raiz.pem|-> <pdf>... (JSON por arquivo) */
public class Main {
    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "selar" -> Selo.aplicar(new File(args[1]), new File(args[2]));
            case "validar" -> {
                File raiz = "-".equals(args[1]) ? null : new File(args[1]);
                StringBuilder out = new StringBuilder("{");
                for (int i = 2; i < args.length; i++) {
                    String r;
                    try {
                        r = Validador.validar(new File(args[i]), raiz);
                    } catch (Exception e) {
                        r = "{\"erro\":\"" + String.valueOf(e).replace("\\", "/").replace("\"", "'") + "\"}";
                    }
                    out.append(i > 2 ? ",\n" : "").append('"').append(args[i]).append("\":").append(r);
                }
                System.out.println(out.append("}"));
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
