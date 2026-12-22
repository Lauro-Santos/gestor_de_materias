package gestormaterias.apresentacao;

import gestormaterias.aplicacao.identidade.Sessao;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;

/** Troca da própria senha; obrigatória depois de uma senha temporária (§7). */
final class TrocaDeSenha {

    private TrocaDeSenha() {
    }

    /** @return a sessão com a senha nova, ou {@code null} se a pessoa desistiu */
    static Sessao pedir(Contexto c, Sessao sessao, String senhaAtualConhecida, boolean temporaria) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(c.palco);
        d.setTitle(temporaria ? "Escolha uma senha nova" : "Trocar minha senha");
        d.setHeaderText(null);
        PasswordField atual = new PasswordField();
        PasswordField nova = new PasswordField();
        PasswordField repetida = new PasswordField();
        VBox erro = new VBox();
        VBox corpo = new VBox(12);
        if (temporaria) {
            corpo.getChildren().add(Ui.texto("Sua senha é temporária. Escolha uma senha nova para continuar.",
                    "texto2"));
        } else {
            corpo.getChildren().add(Ui.campo("Senha atual", atual, null));
        }
        corpo.getChildren().addAll(Ui.campo("Senha nova", nova, "Ao menos 8 caracteres, diferente do login."),
                Ui.campo("Repita a senha nova", repetida, null), erro);
        corpo.setPrefWidth(420);
        d.getDialogPane().setContent(corpo);
        d.getDialogPane().getStylesheets().setAll(c.cena.getStylesheets());
        ButtonType trocar = new ButtonType("Trocar a senha", ButtonType.OK.getButtonData());
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, trocar);
        Sessao[] resultado = new Sessao[1];
        Button ok = (Button) d.getDialogPane().lookupButton(trocar);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            erro.getChildren().clear();
            if (!nova.getText().equals(repetida.getText())) {
                erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, "As senhas não conferem."));
                ev.consume();
                return;
            }
            try {
                resultado[0] = c.s.identidade().trocarMinhaSenha(sessao,
                        temporaria ? senhaAtualConhecida : atual.getText(), nova.getText());
            } catch (RuntimeException e) {
                erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
                ev.consume();
            }
        });
        d.showAndWait();
        return resultado[0];
    }
}
