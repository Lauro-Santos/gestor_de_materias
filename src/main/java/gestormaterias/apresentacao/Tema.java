package gestormaterias.apresentacao;

import java.util.Objects;
import java.util.prefs.Preferences;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;

/**
 * Tema claro, escuro ou igual ao do sistema (padrão). A escolha é de cada pessoa no computador
 * (preferências do usuário do sistema operacional), não da Câmara.
 */
final class Tema {

    enum Escolha {
        SISTEMA("Igual ao sistema"), CLARO("Claro"), ESCURO("Escuro");

        final String nome;

        Escolha(String nome) {
            this.nome = nome;
        }
    }

    private static final String CHAVE = "tema";
    private final Preferences preferencias;
    private Escolha escolha;

    Tema(Preferences preferencias) {
        this.preferencias = Objects.requireNonNull(preferencias);
        Escolha e;
        try {
            e = Escolha.valueOf(preferencias.get(CHAVE, Escolha.SISTEMA.name()));
        } catch (IllegalArgumentException ex) {
            e = Escolha.SISTEMA;
        }
        this.escolha = e;
    }

    Escolha escolha() {
        return escolha;
    }

    void escolher(Escolha nova, Scene cena) {
        escolha = Objects.requireNonNull(nova);
        preferencias.put(CHAVE, nova.name());
        aplicar(cena);
    }

    boolean escuro() {
        return switch (escolha) {
            case CLARO -> false;
            case ESCURO -> true;
            case SISTEMA -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        };
    }

    void aplicar(Scene cena) {
        cena.getStylesheets().setAll(
                recurso(escuro() ? "escuro.css" : "claro.css"),
                recurso("protocola.css"));
    }

    private static String recurso(String nome) {
        return Objects.requireNonNull(Tema.class.getResource(nome), nome).toExternalForm();
    }
}
