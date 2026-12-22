package gestormaterias.apresentacao;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao;
import gestormaterias.dominio.identidade.ContaBloqueada;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextFlow;

/** Tela de entrada: login, senha (com "mostrar"), aviso de Caps Lock e recuperação de acesso (§7). */
final class TelaEntrar {

    private final Contexto c;
    private final Runnable entrou;
    private final TextField login = new TextField();
    private final PasswordField senha = new PasswordField();
    private final TextField senhaVisivel = new TextField();
    private final Label caps = Ui.texto("", "dica");
    private final VBox mensagem = new VBox();
    private final Button entrar;

    TelaEntrar(Contexto c, Runnable entrou) {
        this.c = c;
        this.entrou = entrou;
        this.entrar = Ui.primario("Entrar", this::entrar);
    }

    Parent raiz() {
        // painel da Câmara
        ImageView marca = new ImageView(Aplicativo.imagem("marca-64.png"));
        marca.setFitWidth(36);
        marca.setFitHeight(36);
        marca.setAccessibleText("Ícone do Protocola");
        Label nome = new Label("Protocola");
        nome.getStyleClass().add("marca-nome");
        HBox topo = new HBox(10, marca, nome);
        topo.setAlignment(Pos.CENTER_LEFT);
        Label instituicao = Ui.texto(c.s.instituicao().nomeParaEntrada().orElse("Protocolo legislativo"), "instituicao");
        Label sobre = Ui.texto("Protocolo das matérias legislativas. Funciona neste computador, sem internet; "
                + "os PDFs e os dados ficam na pasta de dados da Câmara.");
        VBox meio = new VBox(10, instituicao, sobre);
        meio.setMaxWidth(440);
        Label versao = Ui.texto("Versão " + Sistema.versao(), "dica");
        versao.setStyle("-fx-text-fill: #A9B7C8");
        VBox painel = new VBox(topo, Ui.espaco(), meio, Ui.espaco(), versao);
        painel.getStyleClass().add("painel-marca");
        painel.setPrefWidth(560);
        painel.setMinWidth(420);

        // formulário
        login.setPromptText("seu login");
        login.setAccessibleText("Login");
        senha.setAccessibleText("Senha");
        senhaVisivel.setAccessibleText("Senha (visível)");
        senhaVisivel.setManaged(false);
        senhaVisivel.setVisible(false);
        senhaVisivel.textProperty().bindBidirectional(senha.textProperty());
        ToggleButton mostrar = new ToggleButton("Mostrar");
        mostrar.getStyleClass().addAll("button", "leve");
        mostrar.setAccessibleText("Mostrar a senha");
        mostrar.selectedProperty().addListener((o, a, n) -> {
            senhaVisivel.setVisible(n);
            senhaVisivel.setManaged(n);
            senha.setVisible(!n);
            senha.setManaged(!n);
            mostrar.setText(n ? "Ocultar" : "Mostrar");
            (n ? senhaVisivel : senha).requestFocus();
        });
        StackPane camposDeSenha = new StackPane(senha, senhaVisivel);
        HBox.setHgrow(camposDeSenha, Priority.ALWAYS);
        HBox linhaSenha = new HBox(8, camposDeSenha, mostrar);
        linhaSenha.setAlignment(Pos.CENTER_LEFT);
        Label rotuloSenha = new Label("Senha");
        rotuloSenha.getStyleClass().add("rotulo");
        rotuloSenha.setLabelFor(senha);
        caps.setStyle("-fx-text-fill: -p-aviso");
        caps.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
        senha.setOnKeyReleased(e -> conferirCaps());
        senha.focusedProperty().addListener((o, a, n) -> conferirCaps());
        login.setOnAction(e -> senha.requestFocus());
        senha.setOnAction(e -> entrar());
        senhaVisivel.setOnAction(e -> entrar());
        entrar.setMaxWidth(Double.MAX_VALUE);
        entrar.setDefaultButton(true);

        Hyperlink codigo = new Hyperlink("código de recuperação");
        codigo.setOnAction(e -> recuperar());
        TextFlow ajuda = new TextFlow(cor(new javafx.scene.text.Text(
                "Esqueceu a senha? Peça ao administrador uma senha temporária. Sem administrador disponível, use o ")),
                codigo, cor(new javafx.scene.text.Text(".")));
        Label bloqueio = Ui.texto("Por segurança, depois de 5 tentativas erradas a conta fica bloqueada por 15 minutos.",
                "dica");

        VBox form = new VBox(14, Ui.titulo("Entrar"), Ui.campo("Login", login, null),
                new VBox(6, rotuloSenha, linhaSenha, caps), mensagem, entrar, ajuda, bloqueio);
        form.setMaxWidth(400);
        form.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        form.setFillWidth(true);
        StackPane direita = new StackPane(form);
        direita.getStyleClass().add("conteudo");
        HBox.setHgrow(direita, Priority.ALWAYS);
        HBox raiz = new HBox(painel, direita);
        Platform.runLater(login::requestFocus);
        return raiz;
    }

    private static javafx.scene.text.Text cor(javafx.scene.text.Text t) {
        t.getStyleClass().add("texto-corrido");
        t.setStyle("-fx-fill: -p-texto2; -fx-font-size: 13px");
        return t;
    }

    private void conferirCaps() {
        boolean ligado = Platform.isKeyLocked(KeyCode.CAPS).orElse(false);
        caps.setText(ligado ? "⇪ Caps Lock está ligado" : "");
    }

    private void entrar() {
        mensagem.getChildren().clear();
        String l = login.getText().strip();
        String sen = senha.getText();
        if (l.isEmpty() || sen.isEmpty()) {
            mostrar(Ui.Nivel.ERRO, "Preencha o login e a senha.");
            (l.isEmpty() ? login : senha).requestFocus();
            return;
        }
        entrar.setDisable(true);
        Ui.emSegundoPlano(() -> c.s.identidade().entrar(l, sen), sessao -> {
            entrar.setDisable(false);
            if (sessao.trocarSenha()) {
                Sessao nova = TrocaDeSenha.pedir(c, sessao, sen, true);
                if (nova == null) {
                    senha.clear();
                    mostrar(Ui.Nivel.INFO, "Para entrar com uma senha temporária é preciso escolher uma senha nova.");
                    return;
                }
                sessao = nova;
            }
            c.sessao = sessao;
            entrou.run();
        }, e -> {
            entrar.setDisable(false);
            senha.clear();
            senha.requestFocus();
            if (e instanceof ContaBloqueada b) {
                mostrar(Ui.Nivel.ERRO, Ui.maiuscula(b.getMessage()) + ". O bloqueio termina em "
                        + c.dataHora(b.ate()) + ".");
            } else {
                mostrar(Ui.Nivel.ERRO, c.falha(e));
            }
        });
    }

    private void mostrar(Ui.Nivel nivel, String texto) {
        mensagem.getChildren().setAll(Ui.aviso(nivel, null, texto));
    }

    /** Recuperação de acesso com o código do suporte ou da Câmara, sem entrar no sistema (§7). */
    private void recuperar() {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(c.palco);
        d.setTitle("Recuperar o acesso");
        d.setHeaderText(null);
        ToggleGroup g = new ToggleGroup();
        RadioButton camara = new RadioButton("Código da Câmara (administrador)");
        RadioButton suporte = new RadioButton("Código do suporte");
        camara.setToggleGroup(g);
        suporte.setToggleGroup(g);
        camara.setSelected(true);
        PasswordField codigo = new PasswordField();
        TextField conta = new TextField();
        PasswordField nova = new PasswordField();
        PasswordField repetida = new PasswordField();
        VBox erro = new VBox();
        VBox corpo = new VBox(12,
                Ui.texto("Use o código impresso ou anotado quando foi gerado. Ele vale uma vez só.", "texto2"),
                new VBox(6, camara, suporte),
                Ui.campo("Código de recuperação", codigo, "Com ou sem os hífens."),
                Ui.campo("Login da conta que vai receber a senha nova", conta, null),
                Ui.campo("Senha nova", nova, "Ao menos 8 caracteres, diferente do login."),
                Ui.campo("Repita a senha nova", repetida, null), erro);
        corpo.setPrefWidth(460);
        d.getDialogPane().setContent(corpo);
        d.getDialogPane().getStylesheets().setAll(c.cena.getStylesheets());
        ButtonType definir = new ButtonType("Definir a senha nova", ButtonType.OK.getButtonData());
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, definir);
        Button ok = (Button) d.getDialogPane().lookupButton(definir);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            erro.getChildren().clear();
            if (!nova.getText().equals(repetida.getText())) {
                erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, "As senhas não conferem."));
                ev.consume();
                return;
            }
            try {
                c.s.identidade().recuperarAcesso(suporte.isSelected() ? CodigoDeRecuperacao.Tipo.SUPORTE
                        : CodigoDeRecuperacao.Tipo.CAMARA, codigo.getText(), conta.getText().strip(), nova.getText());
            } catch (RuntimeException e) {
                erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
                ev.consume();
            }
        });
        if (d.showAndWait().filter(b -> b == definir).isPresent()) {
            login.setText(conta.getText().strip());
            mostrar(Ui.Nivel.OK, "Senha definida. O código usado deixou de valer: depois de entrar, gere outro em "
                    + "Administração › Usuários.");
            senha.requestFocus();
        }
    }
}
