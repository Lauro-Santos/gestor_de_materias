package gestormaterias.apresentacao;

import javafx.application.Application;

/**
 * Ponto de entrada da interface gráfica (§11). Fica separado de {@link Aplicativo} porque, com o
 * JavaFX no classpath, a classe principal não pode estender {@code Application}.
 */
public final class Iniciar {

    private Iniciar() {
    }

    public static void main(String[] args) {
        Application.launch(Aplicativo.class, args);
    }
}
