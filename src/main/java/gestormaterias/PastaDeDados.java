package gestormaterias;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Onde o aplicativo guarda o banco, os PDFs, os logs e os relatórios.
 *
 * <p>Ordem: a pasta informada ao abrir (argumento); a variável de ambiente
 * {@value #VARIAVEL}; e, no aplicativo instalado, a pasta de dados do usuário no sistema
 * operacional. Fora do instalador (console de testes rodando do código) continua
 * {@code dados-de-teste}, na pasta atual. A pasta do programa instalado nunca é usada: no
 * Windows e no macOS ela não aceita gravação por usuário comum.
 */
public final class PastaDeDados {

    /** Variável de ambiente que escolhe outra pasta, por exemplo num disco de dados. */
    public static final String VARIAVEL = "GESTOR_MATERIAS_DADOS";
    /** Propriedade que o instalador define no lançador do aplicativo. */
    public static final String PROPRIEDADE_INSTALADO = "gestormaterias.instalado";
    static final String NOME = "GestorDeMaterias";

    private PastaDeDados() {
    }

    /** Resolve com o ambiente real do processo. */
    public static Path resolver(String[] args) {
        return resolver(args, System.getenv(), System.getProperties().entrySet().stream()
                        .collect(java.util.stream.Collectors.toMap(e -> String.valueOf(e.getKey()),
                                e -> String.valueOf(e.getValue()))),
                Path.of(""));
    }

    static Path resolver(String[] args, Map<String, String> ambiente, Map<String, String> propriedades, Path atual) {
        Path escolhida;
        if (args.length > 0 && !args[0].isBlank()) {
            escolhida = Path.of(args[0]);
        } else if (preenchida(ambiente.get(VARIAVEL))) {
            escolhida = Path.of(ambiente.get(VARIAVEL));
        } else if ("true".equals(propriedades.get(PROPRIEDADE_INSTALADO))) {
            escolhida = padraoDoSistema(propriedades.getOrDefault("os.name", ""),
                    Path.of(propriedades.getOrDefault("user.home", "")), ambiente);
        } else {
            escolhida = atual.resolve("dados-de-teste");
        }
        return escolhida.toAbsolutePath().normalize();
    }

    /**
     * Pasta de dados de aplicativo do usuário, na convenção de cada sistema:
     * Windows {@code %LOCALAPPDATA%\GestorDeMaterias}; macOS
     * {@code ~/Library/Application Support/GestorDeMaterias}; Linux
     * {@code $XDG_DATA_HOME/GestorDeMaterias} ou {@code ~/.local/share/GestorDeMaterias}.
     */
    static Path padraoDoSistema(String sistema, Path casa, Map<String, String> ambiente) {
        String so = sistema.toLowerCase(Locale.ROOT);
        if (so.startsWith("windows")) {
            return Optional.ofNullable(ambiente.get("LOCALAPPDATA")).filter(PastaDeDados::preenchida).map(Path::of)
                    .orElse(casa.resolve("AppData").resolve("Local")).resolve(NOME);
        }
        if (so.startsWith("mac")) {
            return casa.resolve("Library").resolve("Application Support").resolve(NOME);
        }
        return Optional.ofNullable(ambiente.get("XDG_DATA_HOME")).filter(PastaDeDados::preenchida).map(Path::of)
                .orElse(casa.resolve(".local").resolve("share")).resolve(NOME);
    }

    private static boolean preenchida(String s) {
        return s != null && !s.isBlank();
    }
}
