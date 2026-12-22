package gestormaterias.apresentacao;

import gestormaterias.dominio.cadastros.Autor;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** Autores em ordem (o primeiro é o principal): adicionar, subir e remover. */
final class EscolhaDeAutores {

    private final List<Autor> disponiveis;
    private final List<String> escolhidos;
    private final java.util.Map<String, String> nomesConhecidos;
    private final VBox lista = new VBox(6);
    private final ComboBox<Autor> adicionar = new ComboBox<>();

    /** @param nomesConhecidos nomes de autores que podem não estar entre os disponíveis (outro ano) */
    EscolhaDeAutores(List<Autor> disponiveis, List<String> iniciais, java.util.Map<String, String> nomesConhecidos) {
        this.disponiveis = List.copyOf(disponiveis);
        this.escolhidos = new ArrayList<>(iniciais);
        this.nomesConhecidos = nomesConhecidos;
    }

    List<String> escolhidos() {
        return List.copyOf(escolhidos);
    }

    void definir(List<String> ids) {
        escolhidos.clear();
        escolhidos.addAll(ids);
        redesenhar();
    }

    Node raiz() {
        adicionar.setPromptText("Adicionar autor…");
        adicionar.setMaxWidth(420);
        adicionar.setConverter(new StringConverter<>() {
            @Override
            public String toString(Autor a) {
                return a == null ? "" : a.nome();
            }

            @Override
            public Autor fromString(String s) {
                return null;
            }
        });
        adicionar.setOnAction(e -> {
            Autor a = adicionar.getValue();
            if (a != null) {
                escolhidos.add(a.id());
                javafx.application.Platform.runLater(() -> {
                    adicionar.setValue(null);
                    redesenhar();
                });
            }
        });
        redesenhar();
        return new VBox(8, lista, adicionar);
    }

    private String nome(String id) {
        return disponiveis.stream().filter(a -> a.id().equals(id)).findFirst().map(Autor::nome)
                .orElse(nomesConhecidos.getOrDefault(id, "(autor de outro exercício)"));
    }

    private void redesenhar() {
        lista.getChildren().clear();
        if (escolhidos.isEmpty()) {
            lista.getChildren().add(Ui.texto("Nenhum autor escolhido.", "dica"));
        }
        for (int i = 0; i < escolhidos.size(); i++) {
            int pos = i;
            String nome = nome(escolhidos.get(i));
            Label l = new Label((i + 1) + ". " + nome + (i == 0 ? "  (principal)" : ""));
            HBox.setHgrow(l, Priority.ALWAYS);
            l.setMaxWidth(Double.MAX_VALUE);
            Button subir = Ui.botao("↑", () -> {
                escolhidos.add(pos - 1, escolhidos.remove(pos));
                redesenhar();
            }, "leve");
            subir.setAccessibleText("Subir " + nome);
            subir.setDisable(i == 0);
            Button tirar = Ui.botao("Remover", () -> {
                escolhidos.remove(pos);
                redesenhar();
            }, "leve");
            tirar.setAccessibleText("Remover " + nome);
            HBox linha = new HBox(8, l, subir, tirar);
            linha.setAlignment(Pos.CENTER_LEFT);
            lista.getChildren().add(linha);
        }
        adicionar.getItems().setAll(disponiveis.stream().filter(a -> !escolhidos.contains(a.id())).toList());
    }
}
