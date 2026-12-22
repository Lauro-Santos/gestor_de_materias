package gestormaterias.apresentacao;

import gestormaterias.dominio.ErroDeDominio;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** Peças comuns das telas e execução fora da linha da interface. */
final class Ui {

    static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    static final DateTimeFormatter DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm").withResolverStyle(ResolverStyle.STRICT);
    static final DateTimeFormatter DIA_HORA =
            DateTimeFormatter.ofPattern("dd/MM HH:mm").withResolverStyle(ResolverStyle.STRICT);

    /**
     * Uma linha só para o banco e os arquivos: as operações rodam na ordem em que foram pedidas,
     * fora da linha da interface, que continua respondendo.
     */
    private static final ExecutorService TRABALHO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "protocola-trabalho");
        t.setDaemon(true);
        return t;
    });

    enum Nivel {
        OK("ok", "ok"), ATENCAO("atencao", "aviso"), ERRO("erro", "erro"), INFO("info", "info");

        final String classe;
        final String icone;

        Nivel(String classe, String icone) {
            this.classe = classe;
            this.icone = icone;
        }
    }

    record Aviso(Nivel nivel, String titulo, String texto) {
    }

    private Ui() {
    }

    /** Roda {@code tarefa} fora da linha da interface e entrega o resultado nela. */
    static <T> void emSegundoPlano(Callable<T> tarefa, Consumer<T> sucesso, Consumer<Throwable> falha) {
        TRABALHO.submit(() -> {
            try {
                T r = tarefa.call();
                Platform.runLater(() -> sucesso.accept(r));
            } catch (Throwable e) {
                Platform.runLater(() -> falha.accept(e));
            }
        });
    }

    /** Mensagem para a pessoa: regra de negócio diz o motivo; o resto é erro inesperado (vai para o log). */
    static String mensagem(Throwable e) {
        if (e instanceof ErroDeDominio) {
            String m = e.getMessage();
            return m == null || m.isBlank() ? "Não foi possível." : maiuscula(m) + (m.endsWith(".") ? "" : ".");
        }
        return "Erro inesperado: " + e.getClass().getSimpleName()
                + ". Os detalhes ficaram no log técnico (pasta logs, dentro da pasta de dados).";
    }

    static String maiuscula(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(PT_BR) + s.substring(1);
    }

    static Label texto(String t, String... classes) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.getStyleClass().addAll(classes);
        return l;
    }

    static Label titulo(String t) {
        Label l = texto(t, "titulo");
        l.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
        return l;
    }

    static Button botao(String t, Runnable acao, String... classes) {
        Button b = new Button(t);
        b.getStyleClass().addAll(classes);
        b.setOnAction(e -> acao.run());
        b.setMnemonicParsing(false);
        b.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // o texto do botão nunca é cortado
        return b;
    }

    static Button primario(String t, Runnable acao) {
        return botao(t, acao, "primario");
    }

    static VBox cartao(Node... filhos) {
        VBox v = new VBox(10, filhos);
        v.getStyleClass().add("cartao");
        return v;
    }

    static HBox aviso(Aviso a) {
        return aviso(a.nivel(), a.titulo(), a.texto());
    }

    /** Aviso com ícone e título em negrito: o estado nunca depende só da cor. */
    static HBox aviso(Nivel nivel, String titulo, String texto) {
        // título e texto correm na mesma linha e quebram juntos, como num parágrafo
        javafx.scene.text.TextFlow corpo = new javafx.scene.text.TextFlow();
        if (titulo != null && !titulo.isEmpty()) {
            javafx.scene.text.Text t = new javafx.scene.text.Text(titulo + " ");
            t.getStyleClass().addAll("texto-do-aviso", "titulo-do-aviso");
            t.setStyle("-fx-font-weight: bold");
            corpo.getChildren().add(t);
        }
        javafx.scene.text.Text d = new javafx.scene.text.Text(texto == null ? "" : texto);
        d.getStyleClass().add("texto-do-aviso");
        corpo.getChildren().add(d);
        corpo.setLineSpacing(2);
        HBox.setHgrow(corpo, Priority.ALWAYS);
        corpo.setMinWidth(0);
        Node icone = Icones.icone(nivel.icone, 18, Color.web(corDoNivel(nivel)));
        HBox h = new HBox(10, icone, corpo);
        h.setAlignment(Pos.TOP_LEFT);
        h.getStyleClass().addAll("aviso", nivel.classe);
        h.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
        h.setAccessibleText((titulo == null ? "" : titulo + " ") + (texto == null ? "" : texto));
        h.setMinHeight(Region.USE_PREF_SIZE);
        // a altura do texto depende da largura disponível: ícone (18), espaço (10) e margens (28 + 2)
        corpo.prefWidthProperty().bind(javafx.beans.binding.Bindings.max(80, h.widthProperty().subtract(58)));
        return h;
    }

    /** Cor do ícone; o texto do aviso usa as variáveis do tema. */
    private static String corDoNivel(Nivel n) {
        return switch (n) {
            case OK -> "#2E8B57";
            case ATENCAO -> "#B8741A";
            case ERRO -> "#C9434A";
            case INFO -> "#5B7FA8";
        };
    }

    static Label pilula(String t, String classe) {
        Label l = new Label(t);
        l.getStyleClass().addAll("pilula", classe);
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    static Region espaco() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    static VBox campo(String rotulo, Node controle, String dica) {
        Label l = new Label(rotulo);
        l.getStyleClass().add("rotulo");
        l.setLabelFor(controle);
        VBox v = new VBox(6, l, controle);
        if (dica != null) {
            v.getChildren().add(texto(dica, "dica"));
        }
        return v;
    }

    static Insets margem(double v) {
        return new Insets(v);
    }
}
