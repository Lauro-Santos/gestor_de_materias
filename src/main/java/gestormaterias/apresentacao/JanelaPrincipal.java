package gestormaterias.apresentacao;

import gestormaterias.dominio.identidade.Papel;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** Barra lateral com a navegação e a área de conteúdo (protótipo: "Início"). */
final class JanelaPrincipal {

    private final Contexto c;
    private final Runnable sair;
    private final BorderPane raiz = new BorderPane();
    private final Map<String, Button> itens = new LinkedHashMap<>();
    private final Map<String, Supplier<Node>> telas = new LinkedHashMap<>();
    private String atual;

    JanelaPrincipal(Contexto c, Runnable sair) {
        this.c = c;
        this.sair = sair;
    }

    Parent raiz() {
        telas.put("inicio", () -> new TelaInicio(c, this::ir).raiz());
        telas.put("protocolar", () -> TelaEmConstrucao.criar("Protocolar matéria", "importar o PDF, preencher os "
                + "dados, posicionar o selo e protocolar"));
        telas.put("materias", () -> TelaEmConstrucao.criar("Matérias e pesquisa", "pesquisar, ver, corrigir e "
                + "cancelar matérias"));
        telas.put("acervo", () -> TelaEmConstrucao.criar("Acervo de leis", "cadastrar e pesquisar leis"));
        telas.put("relatorios", () -> TelaEmConstrucao.criar("Relatórios", "gerar relatórios em PDF, CSV e XLSX"));
        telas.put("cadastros", () -> TelaEmConstrucao.criar("Tipos e autores", "cadastrar tipos de matéria e autores"));
        telas.put("admin", () -> TelaEmConstrucao.criar("Administração", "usuários, Dados da Câmara, backup, "
                + "pasta externa, auditoria e diagnóstico"));

        raiz.setLeft(lateral());
        ir("inicio");
        c.cena.getAccelerators().put(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN),
                () -> ir("protocolar"));
        c.cena.getAccelerators().put(new KeyCodeCombination(KeyCode.K, KeyCombination.SHORTCUT_DOWN),
                () -> ir("materias"));
        return raiz;
    }

    /** Abre uma seção da barra lateral. */
    void ir(String chave) {
        atual = chave;
        itens.forEach((k, b) -> {
            b.getStyleClass().remove("ativo");
            if (k.equals(chave)) {
                b.getStyleClass().add("ativo");
            }
        });
        Node tela = telas.get(chave).get();
        ScrollPane rolagem = new ScrollPane(tela);
        rolagem.setFitToWidth(true);
        rolagem.getStyleClass().add("conteudo");
        rolagem.setId("conteudo");
        raiz.setCenter(rolagem);
    }

    String atual() {
        return atual;
    }

    private Node lateral() {
        ImageView marca = new ImageView(Aplicativo.imagem("marca-64.png"));
        marca.setFitWidth(30);
        marca.setFitHeight(30);
        Label nome = new Label("Protocola");
        nome.getStyleClass().add("marca-nome");
        Label camara = new Label(c.s.instituicao().nomeParaEntrada().orElse("Dados da Câmara não preenchidos"));
        camara.getStyleClass().add("marca-camara");
        camara.setWrapText(true);
        HBox topo = new HBox(10, marca, new VBox(nome, camara));
        topo.setAlignment(Pos.CENTER_LEFT);
        topo.setStyle("-fx-padding: 4 10 20 10");

        VBox nav = new VBox(2,
                item("inicio", "Início", "inicio", null),
                item("protocolar", "Protocolar matéria", "protocolar", atalho("N")),
                item("materias", "Matérias", "materias", atalho("K")),
                item("acervo", "Acervo de leis", "acervo", null),
                item("relatorios", "Relatórios", "relatorios", null));
        Label gestao = new Label("GESTÃO");
        gestao.getStyleClass().add("grupo");
        nav.getChildren().addAll(gestao, item("cadastros", "Tipos e autores", "cadastros", null));
        if (c.sessao.papel().gestor()) {
            nav.getChildren().add(item("admin", "Administração", "admin", null));
        }
        nav.setAccessibleText("Navegação principal");

        VBox lateral = new VBox(topo, nav, Ui.espaco(), rodape());
        lateral.getStyleClass().add("lateral");
        return lateral;
    }

    private static String atalho(String tecla) {
        return (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac") ? "⌘" : "Ctrl ") + tecla;
    }

    private Button item(String chave, String texto, String icone, String atalho) {
        Button b = new Button(texto);
        b.getStyleClass().add("navegacao");
        b.setGraphic(Icones.icone(icone, 18, Color.web("#D5DEE9")));
        b.setGraphicTextGap(12);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setMnemonicParsing(false);
        if (atalho != null) {
            Label a = new Label(atalho);
            a.getStyleClass().add("atalho");
            StackPane.setAlignment(a, Pos.CENTER_RIGHT);
            b.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
            b.setAccessibleHelp("Atalho: " + atalho);
            HBox conteudo = new HBox(12, Icones.icone(icone, 18, Color.web("#D5DEE9")), new Label(texto), Ui.espaco(), a);
            conteudo.setAlignment(Pos.CENTER_LEFT);
            b.setText(null);
            b.setGraphic(conteudo);
            b.setAccessibleText(texto);
        }
        b.setOnAction(e -> ir(chave));
        itens.put(chave, b);
        return b;
    }

    private Node rodape() {
        String nome = c.sessao.nome();
        String iniciais = nome.length() >= 2 ? nome.substring(0, 2).toUpperCase(Ui.PT_BR) : nome;
        Label avatar = new Label(iniciais);
        avatar.setStyle("-fx-background-color: #2A4A73; -fx-background-radius: 999; -fx-min-width: 36;"
                + " -fx-min-height: 36; -fx-alignment: center; -fx-text-fill: white; -fx-font-weight: bold");
        avatar.setAccessibleText("Usuário");
        Label quem = new Label(nome);
        quem.setStyle("-fx-text-fill: white; -fx-font-weight: bold");
        Label papel = new Label(descricaoDoPapel(c.sessao.papel()));
        papel.getStyleClass().add("marca-camara");
        Button menu = new Button();
        menu.getStyleClass().add("navegacao");
        menu.setGraphic(Icones.icone("sair", 18, Color.web("#D5DEE9")));
        menu.setAccessibleText("Conta, aparência e sair");
        menu.setTooltip(new javafx.scene.control.Tooltip("Conta, aparência e sair"));
        menu.setMaxWidth(44);
        menu.setOnAction(e -> menuDaConta().show(menu, javafx.geometry.Side.TOP, 0, 0));
        HBox h = new HBox(10, avatar, new VBox(quem, papel), Ui.espaco(), menu);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setStyle("-fx-padding: 12 4 0 4; -fx-border-color: #2C4462 transparent transparent transparent");
        return h;
    }

    private static String descricaoDoPapel(Papel p) {
        return Ui.maiuscula(p.descricao());
    }

    private ContextMenu menuDaConta() {
        ToggleGroup g = new ToggleGroup();
        ContextMenu m = new ContextMenu();
        MenuItem rotulo = new MenuItem("Aparência");
        rotulo.setDisable(true);
        m.getItems().add(rotulo);
        for (Tema.Escolha e : Tema.Escolha.values()) {
            RadioMenuItem r = new RadioMenuItem(e == Tema.Escolha.SISTEMA ? "Igual ao sistema (padrão)" : e.nome);
            r.setToggleGroup(g);
            r.setSelected(c.tema.escolha() == e);
            r.setOnAction(ev -> c.tema.escolher(e, c.cena));
            m.getItems().add(r);
        }
        MenuItem senha = new MenuItem("Trocar minha senha…");
        senha.setOnAction(e -> {
            var nova = TrocaDeSenha.pedir(c, c.sessao, null, false);
            if (nova != null) {
                c.sessao = nova;
            }
        });
        MenuItem sairDaConta = new MenuItem("Sair da conta");
        sairDaConta.setOnAction(e -> {
            c.cena.getAccelerators().clear();
            sair.run();
        });
        m.getItems().addAll(new SeparatorMenuItem(), senha, sairDaConta);
        return m;
    }
}
