package gestormaterias.apresentacao;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.VBox;

/** Seção que a interface gráfica ainda não tem: diz o que fazer enquanto isso. */
final class TelaEmConstrucao {

    private TelaEmConstrucao() {
    }

    static Node criar(String titulo, String paraQue) {
        VBox v = new VBox(18, Ui.titulo(titulo), Ui.aviso(Ui.Nivel.INFO, "Esta tela ainda está sendo feita.",
                "Enquanto isso, para " + paraQue + ", feche esta janela e abra o atalho "
                        + "\"Protocola-Console\". Os dois usam os mesmos dados, mas não ao mesmo tempo."));
        v.setPadding(new Insets(28, 32, 28, 32));
        v.setMaxWidth(960);
        return v;
    }
}
