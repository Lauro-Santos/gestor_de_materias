package gestormaterias.apresentacao;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Tela de falha ao abrir (por exemplo, o aplicativo já está aberto com esta pasta de dados). */
final class TelaDeErro {

    private TelaDeErro() {
    }

    static Parent criar(String titulo, String texto, Runnable fechar) {
        VBox v = new VBox(16, Ui.aviso(Ui.Nivel.ERRO, titulo + ".", texto), Ui.primario("Fechar", fechar));
        v.setMaxWidth(640);
        v.setAlignment(Pos.CENTER_LEFT);
        StackPane raiz = new StackPane(v);
        raiz.getStyleClass().add("conteudo");
        return raiz;
    }
}
