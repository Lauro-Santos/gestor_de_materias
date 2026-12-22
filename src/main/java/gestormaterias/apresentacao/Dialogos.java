package gestormaterias.apresentacao;

import gestormaterias.aplicacao.relatorios.FormatoDeRelatorio;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Function;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;

/** Diálogos comuns: confirmação, formulário com validação, senha e exportação de relatório. */
final class Dialogos {

    private Dialogos() {
    }

    /** Confirmação; o botão padrão é o de voltar, para não confirmar sem querer. */
    static boolean confirmar(Contexto c, String titulo, Node corpo, String sim) {
        return formulario(c, titulo, corpo, sim, () -> null).isPresent();
    }

    /**
     * Formulário: {@code acao} roda ao confirmar; se lançar, a mensagem aparece no próprio diálogo,
     * que continua aberto. Devolve o resultado da ação, ou vazio se a pessoa desistiu.
     */
    static <T> Optional<T> formulario(Contexto c, String titulo, Node corpo, String sim, Callable<T> acao) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(c.palco);
        d.setTitle(titulo);
        d.setHeaderText(null);
        VBox erro = new VBox();
        VBox v = new VBox(12, Ui.texto(titulo, "subtitulo"), corpo, erro);
        v.setPrefWidth(560);
        d.getDialogPane().setContent(v);
        d.getDialogPane().getStylesheets().setAll(c.cena.getStylesheets());
        ButtonType ok = new ButtonType(sim, ButtonBar.ButtonData.OK_DONE);
        ButtonType nao = new ButtonType("Voltar", ButtonBar.ButtonData.CANCEL_CLOSE);
        d.getDialogPane().getButtonTypes().addAll(nao, ok);
        Button botaoOk = (Button) d.getDialogPane().lookupButton(ok);
        botaoOk.getStyleClass().add("primario");
        Object[] resultado = new Object[1];
        boolean[] feito = new boolean[1];
        botaoOk.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            erro.getChildren().clear();
            try {
                resultado[0] = acao.call();
                feito[0] = true;
            } catch (Exception e) {
                erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
                ev.consume();
            }
        });
        d.showAndWait();
        @SuppressWarnings("unchecked")
        T t = (T) resultado[0];
        return feito[0] ? Optional.of(t == null ? sentinela() : t) : Optional.empty();
    }

    @SuppressWarnings("unchecked")
    private static <T> T sentinela() {
        return (T) Boolean.TRUE;
    }

    /** Pede a senha da própria pessoa para um ato oficial e roda {@code acao} com ela. */
    static <T> Optional<T> comSenha(Contexto c, String titulo, Node explicacao, String sim, Function<String, T> acao) {
        PasswordField senha = new PasswordField();
        VBox corpo = new VBox(12, explicacao, Ui.campo("Confirme com a sua senha", senha, null));
        javafx.application.Platform.runLater(senha::requestFocus);
        return formulario(c, titulo, corpo, sim, () -> acao.apply(senha.getText()));
    }

    /** Campo de data em dd/mm/aaaa. */
    static DatePicker data(LocalDate inicial) {
        DatePicker d = new DatePicker(inicial);
        d.setPromptText("dd/mm/aaaa");
        d.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(LocalDate v) {
                return v == null ? "" : v.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"));
            }

            @Override
            public LocalDate fromString(String s) {
                if (s == null || s.isBlank()) {
                    return null;
                }
                try {
                    return LocalDate.parse(s.strip(), java.time.format.DateTimeFormatter.ofPattern("d/M/uuuu"));
                } catch (java.time.format.DateTimeParseException e) {
                    return null;
                }
            }
        });
        return d;
    }

    /** O que a pessoa escolheu para gravar um relatório. */
    record Destino(FormatoDeRelatorio formato, char separador, Path pasta) {
    }

    /** Gera um relatório: escolhe formato e pasta, grava e oferece abrir o arquivo. */
    static void exportar(Contexto c, String titulo, Node extra, Function<Destino, Path> gravar) {
        ToggleGroup g = new ToggleGroup();
        RadioButton pdf = new RadioButton("PDF");
        RadioButton csv = new RadioButton("CSV (planilha em texto)");
        RadioButton xlsx = new RadioButton("XLSX (Excel)");
        for (RadioButton r : new RadioButton[] {pdf, csv, xlsx}) {
            r.setToggleGroup(g);
        }
        pdf.setSelected(true);
        ToggleGroup gs = new ToggleGroup();
        RadioButton pontoEVirgula = new RadioButton("; (Excel em português)");
        RadioButton virgula = new RadioButton(",");
        pontoEVirgula.setToggleGroup(gs);
        virgula.setToggleGroup(gs);
        pontoEVirgula.setSelected(true);
        HBox separador = new HBox(16, pontoEVirgula, virgula);
        VBox caixaSeparador = Ui.campo("Separador do CSV", separador, null);
        caixaSeparador.visibleProperty().bind(csv.selectedProperty());
        caixaSeparador.managedProperty().bind(csv.selectedProperty());
        TextField pasta = new TextField(c.pasta.resolve("relatorios").toString());
        HBox.setHgrow(pasta, Priority.ALWAYS);
        Button escolher = Ui.botao("Escolher…", () -> {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Pasta do relatório");
            Path atual = Path.of(pasta.getText());
            if (Files.isDirectory(atual)) {
                dc.setInitialDirectory(atual.toFile());
            }
            java.io.File f = dc.showDialog(c.palco);
            if (f != null) {
                pasta.setText(f.getAbsolutePath());
            }
        }, "leve");
        VBox corpo = new VBox(14);
        if (extra != null) {
            corpo.getChildren().add(extra);
        }
        corpo.getChildren().addAll(Ui.campo("Formato", new HBox(16, pdf, csv, xlsx), null), caixaSeparador,
                Ui.campo("Pasta", new HBox(8, pasta, escolher), "O nome do arquivo leva a data e a hora; nada é "
                        + "sobrescrito."));
        Optional<Path> gravado = formulario(c, titulo, corpo, "Gerar o relatório", () -> {
            FormatoDeRelatorio f = pdf.isSelected() ? FormatoDeRelatorio.PDF
                    : csv.isSelected() ? FormatoDeRelatorio.CSV : FormatoDeRelatorio.XLSX;
            Path p = Path.of(pasta.getText().strip());
            Files.createDirectories(p);
            return gravar.apply(new Destino(f, virgula.isSelected() ? ',' : ';', p));
        });
        gravado.ifPresent(arquivo -> {
            if (confirmar(c, "Relatório gravado", Ui.texto(arquivo.toString(), "texto2"), "Abrir o relatório")) {
                c.abrir(arquivo);
            }
        });
    }
}
