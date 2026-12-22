package gestormaterias.apresentacao;

import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Tipos de matéria (com selo padrão e comparação com as leis) e autores por exercício (§2, §4). */
final class TelaCadastros {

    private final Contexto c;
    private final VBox raiz = new VBox(18);
    private final VBox tipos = new VBox(14);
    private final VBox autores = new VBox(14);
    private int exercicio;
    private final boolean podeGerir;

    TelaCadastros(Contexto c) {
        this.c = c;
        this.exercicio = c.s.materias().exercicioAtual();
        this.podeGerir = c.s.identidade().pode(c.sessao, Permissao.GERIR_CADASTROS);
    }

    Node raiz() {
        raiz.setPadding(new Insets(28, 32, 28, 32));
        TabPane abas = new TabPane(new Tab("Tipos de matéria", tipos), new Tab("Autores", autores));
        abas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        raiz.getChildren().setAll(Ui.titulo("Tipos e autores"), abas);
        if (!podeGerir) {
            raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.INFO, "Só consulta.",
                    "Sua conta não tem permissão para cadastrar ou alterar tipos e autores."));
        }
        carregarTipos();
        carregarAutores();
        return raiz;
    }

    private void erro(VBox alvo, Throwable e) {
        alvo.getChildren().add(Math.min(1, alvo.getChildren().size()), Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
    }

    // ------------------------------------------------------------------ tipos

    private record LinhaTipo(TipoDeMateria tipo, boolean comparaComLeis) {
    }

    private void carregarTipos() {
        tipos.setPadding(new Insets(16, 0, 0, 0));
        tipos.getChildren().setAll(Aplicativo.carregando("Carregando…"));
        Ui.emSegundoPlano(() -> c.s.tipos().listar(c.sessao, true).stream()
                .map(t -> new LinhaTipo(t, c.s.tipos().comparaComLeis(c.sessao, t.id()))).toList(), this::mostrarTipos,
                e -> erro(tipos, e));
    }

    private void mostrarTipos(List<LinhaTipo> lista) {
        TableView<LinhaTipo> t = new TableView<>();
        t.setPlaceholder(new Label("Nenhum tipo cadastrado."));
        t.getColumns().add(col("Nome", 260, l -> l.tipo().nome()));
        t.getColumns().add(col("Sigla", 90, l -> l.tipo().sigla().orElse("—")));
        t.getColumns().add(col("Descrição", 300, l -> l.tipo().descricao().orElse("")));
        t.getColumns().add(col("Compara com as leis", 150, l -> l.comparaComLeis() ? "sim" : "não"));
        t.getColumns().add(situacao(l -> l.tipo().ativo()));
        t.getItems().setAll(lista);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPrefHeight(Math.max(220, 46 + 40 * lista.size()));
        var sel = t.getSelectionModel().selectedItemProperty();
        Button novo = Ui.primario("Cadastrar tipo", () -> editarTipo(null));
        Button alterar = Ui.botao("Alterar", () -> editarTipo(sel.get().tipo()), "leve");
        Button ativar = Ui.botao("Ativar ou desativar", () -> Ui.emSegundoPlano(() -> c.s.tipos().ativar(c.sessao,
                sel.get().tipo().id(), !sel.get().tipo().ativo()), x -> carregarTipos(), e -> erro(tipos, e)), "leve");
        Button selo = Ui.botao("Selo padrão…", () -> seloPadrao(sel.get().tipo()), "leve");
        Button leis = Ui.botao("Comparar com as leis", () -> {
            LinhaTipo l = sel.get();
            Ui.emSegundoPlano(() -> {
                c.s.tipos().definirComparaComLeis(c.sessao, l.tipo().id(), !l.comparaComLeis());
                return Boolean.TRUE;
            }, x -> carregarTipos(), e -> erro(tipos, e));
        }, "leve");
        leis.setAccessibleHelp("Liga ou desliga a comparação da ementa com as leis do acervo ao protocolar.");
        Button excluir = Ui.botao("Excluir", () -> {
            TipoDeMateria tp = sel.get().tipo();
            if (Dialogos.confirmar(c, "Excluir " + tp.nome() + "?", Ui.texto("Só tipos nunca usados podem ser "
                    + "excluídos. A exclusão fica na auditoria.", "texto2"), "Excluir")) {
                Ui.emSegundoPlano(() -> {
                    c.s.tipos().excluir(c.sessao, tp.id());
                    return Boolean.TRUE;
                }, x -> carregarTipos(), e -> erro(tipos, e));
            }
        }, "leve", "perigo-texto");
        for (Button b : new Button[] {alterar, ativar, selo, leis, excluir}) {
            b.disableProperty().bind(sel.isNull());
        }
        excluir.setVisible(c.sessao.papel().gestor());
        excluir.setManaged(c.sessao.papel().gestor());
        FlowPane acoes = new FlowPane(8, 8, novo, alterar, ativar, selo, leis, excluir);
        acoes.setDisable(!podeGerir);
        tipos.getChildren().setAll(acoes, t, Ui.texto("Tipo inativo não aparece no protocolo, mas continua nas "
                + "matérias já protocoladas. A sigla vai na identificação (ex.: PL 001/2026).", "dica"));
    }

    private void editarTipo(TipoDeMateria atual) {
        TextField nome = new TextField(atual == null ? "" : atual.nome());
        TextField sigla = new TextField(atual == null ? "" : atual.sigla().orElse(""));
        sigla.setPrefColumnCount(8);
        TextField descricao = new TextField(atual == null ? "" : atual.descricao().orElse(""));
        VBox corpo = new VBox(12, Ui.campo("Nome", nome, "Ex.: Projeto de Lei"),
                Ui.campo("Sigla (opcional)", sigla, "Ex.: PL"), Ui.campo("Descrição (opcional)", descricao, null));
        javafx.application.Platform.runLater(nome::requestFocus);
        Dialogos.formulario(c, atual == null ? "Cadastrar tipo de matéria" : "Alterar " + atual.nome(), corpo,
                "Salvar", () -> atual == null
                        ? c.s.tipos().cadastrar(c.sessao, nome.getText(), vazio(sigla), vazio(descricao))
                        : c.s.tipos().alterar(c.sessao, atual.id(), nome.getText(), vazio(sigla), vazio(descricao)))
                .ifPresent(x -> carregarTipos());
    }

    private static String vazio(TextField t) {
        return t.getText().isBlank() ? null : t.getText().strip();
    }

    private void seloPadrao(TipoDeMateria tipo) {
        ConfiguracaoDoSelo atual = c.s.tipos().seloPadrao(c.sessao, tipo.id());
        ConfiguracaoDoSelo[] escolhido = {atual};
        EditorDoSelo editor = new EditorDoSelo(c, atual, 1, EditorDoSelo.folhaA4(), cfg -> escolhido[0] = cfg).soPadrao();
        VBox corpo = new VBox(12, Ui.texto("Novos rascunhos deste tipo começam com este selo. Em cada matéria ainda dá "
                + "para mudar a posição. Folha A4 só de referência.", "texto2"), editor.raiz());
        Dialogos.formulario(c, "Selo padrão: " + tipo.nome(), corpo, "Salvar o selo padrão", () -> {
            c.s.tipos().definirSeloPadrao(c.sessao, tipo.id(), escolhido[0]);
            return Boolean.TRUE;
        }).ifPresent(x -> carregarTipos());
    }

    // ------------------------------------------------------------------ autores

    private void carregarAutores() {
        autores.setPadding(new Insets(16, 0, 0, 0));
        autores.getChildren().setAll(Aplicativo.carregando("Carregando…"));
        int ex = exercicio;
        Ui.emSegundoPlano(() -> c.s.autores().listar(c.sessao, ex, true), this::mostrarAutores, e -> erro(autores, e));
    }

    private void mostrarAutores(List<Autor> lista) {
        ComboBox<Integer> ano = anos(exercicio);
        ano.setOnAction(e -> {
            exercicio = ano.getValue();
            carregarAutores();
        });
        HBox topo = new HBox(10, new Label("Exercício"), ano, Ui.texto("Os autores são cadastrados por ano.", "dica"));
        topo.setAlignment(Pos.CENTER_LEFT);
        TableView<Autor> t = new TableView<>();
        t.setPlaceholder(new Label("Nenhum autor em " + exercicio + "."));
        t.getColumns().add(col("Nome", 380, Autor::nome));
        t.getColumns().add(col("Natureza", 160, a -> a.natureza() == NaturezaAutor.PESSOA ? "pessoa" : "órgão"));
        t.getColumns().add(situacao(Autor::ativo));
        t.getItems().setAll(lista);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPrefHeight(Math.max(220, 46 + 40 * lista.size()));
        var sel = t.getSelectionModel().selectedItemProperty();
        Button novo = Ui.primario("Cadastrar autor", () -> editarAutor(null));
        Button alterar = Ui.botao("Alterar", () -> editarAutor(sel.get()), "leve");
        Button ativar = Ui.botao("Ativar ou desativar", () -> Ui.emSegundoPlano(() -> c.s.autores().ativar(c.sessao,
                sel.get().id(), !sel.get().ativo()), x -> carregarAutores(), e -> erro(autores, e)), "leve");
        Button copiar = Ui.botao("Copiar de outro ano…", this::copiar, "leve");
        Button excluir = Ui.botao("Excluir", () -> {
            Autor a = sel.get();
            if (Dialogos.confirmar(c, "Excluir " + a.nome() + "?", Ui.texto("Só autores nunca usados podem ser "
                    + "excluídos. A exclusão fica na auditoria.", "texto2"), "Excluir")) {
                Ui.emSegundoPlano(() -> {
                    c.s.autores().excluir(c.sessao, a.id());
                    return Boolean.TRUE;
                }, x -> carregarAutores(), e -> erro(autores, e));
            }
        }, "leve", "perigo-texto");
        for (Button b : new Button[] {alterar, ativar, excluir}) {
            b.disableProperty().bind(sel.isNull());
        }
        excluir.setVisible(c.sessao.papel().gestor());
        excluir.setManaged(c.sessao.papel().gestor());
        FlowPane acoes = new FlowPane(8, 8, novo, alterar, ativar, copiar, excluir);
        acoes.setDisable(!podeGerir);
        autores.getChildren().setAll(topo, acoes, t);
    }

    private void editarAutor(Autor atual) {
        TextField nome = new TextField(atual == null ? "" : atual.nome());
        ToggleGroup g = new ToggleGroup();
        RadioButton pessoa = new RadioButton("Pessoa (vereador ou outra pessoa física)");
        RadioButton orgao = new RadioButton("Órgão (Mesa Diretora, comissão, Poder Executivo…)");
        pessoa.setToggleGroup(g);
        orgao.setToggleGroup(g);
        (atual != null && atual.natureza() == NaturezaAutor.ORGAO ? orgao : pessoa).setSelected(true);
        VBox corpo = new VBox(12, Ui.campo("Nome", nome, "Como deve sair no selo e nos relatórios."),
                Ui.campo("Natureza", new VBox(6, pessoa, orgao), null));
        javafx.application.Platform.runLater(nome::requestFocus);
        NaturezaAutor[] n = new NaturezaAutor[1];
        Dialogos.formulario(c, atual == null ? "Cadastrar autor em " + exercicio : "Alterar " + atual.nome(), corpo,
                "Salvar", () -> {
                    n[0] = pessoa.isSelected() ? NaturezaAutor.PESSOA : NaturezaAutor.ORGAO;
                    return atual == null ? c.s.autores().cadastrar(c.sessao, exercicio, nome.getText(), n[0])
                            : c.s.autores().alterar(c.sessao, atual.id(), nome.getText(), n[0]);
                }).ifPresent(x -> carregarAutores());
    }

    private void copiar() {
        ComboBox<Integer> origem = anos(exercicio - 1);
        FlowPane caixas = new FlowPane(12, 8);
        List<Map<CheckBox, String>> mapa = new java.util.ArrayList<>(List.of(Map.of()));
        Runnable carregar = () -> {
            List<Autor> candidatos = c.s.autores().listar(c.sessao, origem.getValue(), false);
            caixas.getChildren().clear();
            java.util.LinkedHashMap<CheckBox, String> m = new java.util.LinkedHashMap<>();
            for (Autor a : candidatos) {
                CheckBox cb = new CheckBox(a.nome());
                cb.setSelected(true);
                m.put(cb, a.id());
                caixas.getChildren().add(cb);
            }
            if (candidatos.isEmpty()) {
                caixas.getChildren().add(Ui.texto("Não há autores ativos em " + origem.getValue() + ".", "dica"));
            }
            mapa.set(0, m);
        };
        origem.setOnAction(e -> carregar.run());
        carregar.run();
        VBox corpo = new VBox(12, Ui.campo("Copiar de", origem, null), Ui.campo("Autores (desmarque quem não "
                + "continua)", caixas, null));
        Dialogos.formulario(c, "Copiar autores para " + exercicio, corpo, "Copiar", () -> c.s.autores().copiar(c.sessao,
                mapa.get(0).entrySet().stream().filter(e -> e.getKey().isSelected()).map(Map.Entry::getValue)
                        .collect(Collectors.toList()), exercicio)).ifPresent(x -> carregarAutores());
    }

    // ------------------------------------------------------------------ apoio

    static ComboBox<Integer> anos(int escolhido) {
        int atual = java.time.Year.now().getValue();
        ComboBox<Integer> cb = new ComboBox<>();
        for (int a = Math.max(atual, escolhido) + 1; a >= Math.min(atual, escolhido) - 15; a--) {
            cb.getItems().add(a);
        }
        cb.setValue(escolhido);
        return cb;
    }

    private static <T> TableColumn<T, String> col(String nome, double largura, Function<T, String> valor) {
        TableColumn<T, String> col = new TableColumn<>(nome);
        col.setPrefWidth(largura);
        col.setCellValueFactory(v -> new ReadOnlyStringWrapper(valor.apply(v.getValue())));
        return col;
    }

    private static <T> TableColumn<T, T> situacao(Function<T, Boolean> ativo) {
        TableColumn<T, T> col = new TableColumn<>("Situação");
        col.setPrefWidth(110);
        col.setCellValueFactory(v -> new ReadOnlyObjectWrapper<>(v.getValue()));
        col.setCellFactory(x -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(T item, boolean vazio) {
                super.updateItem(item, vazio);
                setGraphic(vazio || item == null ? null : ativo.apply(item) ? Ui.pilula("Ativo", "ok")
                        : Ui.pilula("Inativo", "atencao"));
            }
        });
        return col;
    }
}
