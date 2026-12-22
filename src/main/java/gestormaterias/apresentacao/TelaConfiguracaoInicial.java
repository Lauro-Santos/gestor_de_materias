package gestormaterias.apresentacao;

import gestormaterias.aplicacao.identidade.NovaConta;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Primeira abertura com o banco vazio: contas de suporte e do primeiro administrador (§7). */
final class TelaConfiguracaoInicial {

    private final Contexto c;
    private final Runnable pronto;
    private final Conta suporte = new Conta("Conta de suporte",
            "Para a manutenção do sistema. Não é bloqueada por senhas erradas.");
    private final Conta administrador = new Conta("Conta do administrador",
            "A pessoa responsável pelo protocolo na Câmara; ela cria as demais contas.");
    private final VBox mensagem = new VBox();
    private final Button criar;

    TelaConfiguracaoInicial(Contexto c, Runnable pronto) {
        this.c = c;
        this.pronto = pronto;
        this.criar = Ui.primario("Criar as contas", this::criar);
    }

    private static final class Conta {
        final TextField login = new TextField();
        final TextField nome = new TextField();
        final PasswordField senha = new PasswordField();
        final PasswordField repetida = new PasswordField();
        final VBox caixa;

        Conta(String titulo, String explicacao) {
            caixa = Ui.cartao(Ui.texto(titulo, "subtitulo"), Ui.texto(explicacao, "dica"),
                    Ui.campo("Login", login, null), Ui.campo("Nome completo", nome, null),
                    Ui.campo("Senha", senha, null), Ui.campo("Repita a senha", repetida, null));
            HBox.setHgrow(caixa, Priority.ALWAYS);
            caixa.setPrefWidth(420);
        }
    }

    Parent raiz() {
        VBox topo = new VBox(8, Ui.titulo("Configuração inicial"),
                Ui.texto("Este é um banco novo, sem usuários. Crie a conta de suporte e a do primeiro administrador. "
                        + "Senhas: ao menos 8 caracteres e diferentes do login.", "texto2"));
        HBox contas = new HBox(20, suporte.caixa, administrador.caixa);
        criar.setDefaultButton(true);
        HBox acoes = new HBox(12, criar);
        acoes.setAlignment(Pos.CENTER_LEFT);
        VBox restaurar = new VBox(6, Ui.aviso(Ui.Nivel.INFO, "Este computador substitui outro?",
                "Para trazer os dados de um backup em vez de criar as contas, feche esta janela, abra o atalho "
                        + "\"Protocola-Console\" e escolha R na configuração inicial. "
                        + "A restauração pela interface gráfica ainda vai ser feita."));
        VBox corpo = new VBox(24, topo, contas, mensagem, acoes, restaurar);
        corpo.setPadding(new Insets(40, 48, 40, 48));
        corpo.setMaxWidth(980);
        ScrollPane rolagem = new ScrollPane(corpo);
        rolagem.setFitToWidth(true);
        rolagem.getStyleClass().add("conteudo");
        Platform.runLater(suporte.login::requestFocus);
        return rolagem;
    }

    private void criar() {
        mensagem.getChildren().clear();
        for (Conta conta : new Conta[] {suporte, administrador}) {
            if (!conta.senha.getText().equals(conta.repetida.getText())) {
                mensagem.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null,
                        "As senhas da " + (conta == suporte ? "conta de suporte" : "conta do administrador")
                                + " não conferem."));
                conta.repetida.requestFocus();
                return;
            }
        }
        NovaConta s = new NovaConta(suporte.login.getText().strip(), suporte.nome.getText().strip(),
                suporte.senha.getText());
        NovaConta a = new NovaConta(administrador.login.getText().strip(), administrador.nome.getText().strip(),
                administrador.senha.getText());
        criar.setDisable(true);
        Ui.emSegundoPlano(() -> {
            c.s.identidade().configurarPrimeiroAcesso(s, a);
            return Boolean.TRUE;
        }, ok -> pronto.run(), e -> {
            criar.setDisable(false);
            mensagem.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, "Não foi possível criar as contas.", c.falha(e)));
        });
    }
}
