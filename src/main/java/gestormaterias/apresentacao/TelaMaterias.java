package gestormaterias.apresentacao;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.aplicacao.relatorios.TipoDeRelatorio;
import gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar;
import gestormaterias.aplicacao.documentos.SobreposicaoAConfirmar;
import gestormaterias.aplicacao.documentos.SobreposicaoDoSelo;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.externa.EstadoDaCopia;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.FormatoNumero;
import gestormaterias.dominio.numeracao.Sequencia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.OrdemDaPesquisa;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * Matérias (§10, §11): pesquisa rápida, filtros e texto dos PDFs; resultado com exportação;
 * detalhes com versões, cópia externa e auditoria; correção e cancelamento com senha; e a
 * situação da numeração.
 */
final class TelaMaterias {

    private final Contexto c;
    private final VBox raiz = new VBox(18);
    private final int exercicioAtual;
    private FiltroDeMaterias filtro;
    private int pagina = 1;
    private final TextField busca = new TextField();
    private final CheckBox noTexto = new CheckBox("Também no texto dos PDFs");

    TelaMaterias(Contexto c) {
        this.c = c;
        this.exercicioAtual = c.s.materias().exercicioAtual();
        this.filtro = FiltroDeMaterias.doExercicio(exercicioAtual);
    }

    Node raiz() {
        raiz.setPadding(new Insets(28, 32, 28, 32));
        if (!c.s.identidade().pode(c.sessao, Permissao.CONSULTAR)) {
            raiz.getChildren().setAll(Ui.titulo("Matérias"), Ui.aviso(Ui.Nivel.INFO, "Sem permissão.",
                    "Sua conta não tem permissão para consultar matérias."));
            return raiz;
        }
        pesquisar();
        return raiz;
    }

    // ------------------------------------------------------------------ pesquisa e resultado

    private Node cabecalho() {
        busca.setPromptText("Protocolo geral (45 ou 45/2026), sigla e número (PL 12/2026) ou palavras da ementa");
        busca.setAccessibleText("Pesquisa rápida");
        HBox.setHgrow(busca, Priority.ALWAYS);
        busca.setOnAction(e -> rapida());
        Button ir = Ui.primario("Pesquisar", this::rapida);
        Button filtros = Ui.botao("Filtros…", this::filtros, "leve");
        Button numeracao = Ui.botao("Numeração", this::numeracao, "leve");
        HBox linha = new HBox(10, busca, ir, filtros, numeracao);
        linha.setAlignment(Pos.CENTER_LEFT);
        return new VBox(12, Ui.titulo("Matérias"), linha, noTexto);
    }

    private void rapida() {
        String texto = busca.getText().strip();
        boolean integral = noTexto.isSelected() && !texto.isEmpty();
        Ui.emSegundoPlano(() -> {
            if (integral) {
                while (c.s.pesquisa().lerPendentes(c.sessao, 50) > 0) {
                    // lê o texto dos PDFs guardados antes da pesquisa documental (só na primeira vez)
                }
                return new FiltroDeMaterias.Construtor().situacao(SituacaoNaPesquisa.TODAS).textoIntegral(texto)
                        .ordem(OrdemDaPesquisa.RELEVANCIA).montar();
            }
            return texto.isEmpty() ? FiltroDeMaterias.doExercicio(exercicioAtual) : c.s.pesquisa().rapida(c.sessao, texto);
        }, f -> {
            filtro = f;
            pagina = 1;
            pesquisar();
        }, e -> mostrarErro(e));
    }

    private void mostrarErro(Throwable e) {
        raiz.getChildren().add(Math.min(1, raiz.getChildren().size()), Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
    }

    void pesquisar() {
        raiz.getChildren().setAll(cabecalho(), Aplicativo.carregando("Pesquisando…"));
        Ui.emSegundoPlano(() -> c.s.pesquisa().pesquisar(c.sessao, filtro, pagina, ServicoDePesquisa.TAMANHO_PADRAO),
                this::resultado, e -> {
                    raiz.getChildren().setAll(cabecalho());
                    mostrarErro(e);
                });
    }

    private void resultado(ServicoDePesquisa.Pagina p) {
        Label resumo = Ui.texto(p.total() + (p.total() == 1 ? " matéria" : " matérias")
                + (p.total() > 0 ? " · página " + p.pagina() + " de " + p.paginas() : "") + " · " + descrever(filtro)
                + " · ordem: " + filtro.ordem().descricao(), "texto2");
        TableView<Materia> t = new TableView<>();
        t.setPlaceholder(new Label("Nenhuma matéria encontrada."));
        t.getColumns().add(coluna("Protocolo", 90, m -> m.vigente().protocoloGeral()));
        t.getColumns().add(coluna("Matéria", 120, m -> m.vigente().identificacao()));
        TableColumn<Materia, String> ementa = coluna("Ementa", 380, m -> m.vigente().ementa()
                + p.trecho(m.id()).map(tr -> "\n… " + tr).orElse(""));
        ementa.setCellFactory(col -> new TableCell<>() {
            private final Label l = new Label();

            {
                l.setWrapText(true);
                l.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                l.prefWidthProperty().bind(widthProperty().subtract(16));
            }

            @Override
            protected void updateItem(String item, boolean vazio) {
                super.updateItem(item, vazio);
                l.setText(vazio ? null : item);
                setGraphic(vazio ? null : l);
            }
        });
        t.getColumns().add(ementa);
        t.getColumns().add(coluna("Autores", 170, m -> m.vigente().autores().stream().map(AutorDaVersao::nome)
                .collect(Collectors.joining("; "))));
        t.getColumns().add(coluna("Data", 150, m -> c.dataHora(m.vigente().dataOficial())));
        TableColumn<Materia, Materia> situacao = new TableColumn<>("Situação");
        situacao.setPrefWidth(130);
        situacao.setMinWidth(130);
        situacao.setSortable(false);
        situacao.setCellValueFactory(v -> new ReadOnlyObjectWrapper<>(v.getValue()));
        situacao.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Materia m, boolean vazio) {
                super.updateItem(m, vazio);
                if (vazio || m == null) {
                    setGraphic(null);
                    return;
                }
                boolean canc = m.estado() == EstadoMateria.CANCELADA;
                VBox v = new VBox(2, Ui.pilula(canc ? "Cancelada" : "Protocolada", canc ? "erro" : "ok"));
                if (m.vigente().versao() > 1) {
                    v.getChildren().add(Ui.texto("corrigida (v" + m.vigente().versao() + ")", "dica"));
                }
                setGraphic(v);
            }
        });
        t.getColumns().add(situacao);
        t.getItems().setAll(p.materias());
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        t.setPrefHeight(Math.max(260, 48 + 64 * p.materias().size()));
        t.setRowFactory(tv -> {
            javafx.scene.control.TableRow<Materia> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    detalhe(row.getItem().id());
                }
            });
            return row;
        });
        t.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && t.getSelectionModel().getSelectedItem() != null) {
                detalhe(t.getSelectionModel().getSelectedItem().id());
            }
        });
        t.setAccessibleText("Resultado da pesquisa. Enter ou dois cliques abrem a matéria.");
        Button ver = Ui.botao("Ver a matéria", () -> {
            Materia m = t.getSelectionModel().getSelectedItem();
            if (m != null) {
                detalhe(m.id());
            }
        }, "leve");
        ver.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
        Button anterior = Ui.botao("‹ Anterior", () -> {
            pagina--;
            pesquisar();
        }, "leve");
        anterior.setDisable(p.pagina() <= 1);
        Button proxima = Ui.botao("Próxima ›", () -> {
            pagina++;
            pesquisar();
        }, "leve");
        proxima.setDisable(p.pagina() >= p.paginas());
        Button exportar = Ui.botao("Exportar este resultado", () -> Dialogos.exportar(c, "Exportar o resultado",
                null, d -> c.s.relatorios().exportar(c.sessao, TipoDeRelatorio.RESULTADO_DA_PESQUISA, filtro,
                        d.formato(), d.pasta(), d.separador())), "leve");
        exportar.setDisable(!c.s.identidade().pode(c.sessao, Permissao.EXPORTAR) || p.total() == 0);
        HBox acoes = new HBox(10, ver, Ui.espaco(), anterior, proxima, exportar);
        acoes.setAlignment(Pos.CENTER_LEFT);
        raiz.getChildren().setAll(cabecalho(), resumo, Ui.cartao(t, acoes));
    }

    private String descrever(FiltroDeMaterias f) {
        List<String> partes = new ArrayList<>();
        partes.add(f.exercicio() == null ? "todos os exercícios" : "exercício " + f.exercicio());
        if (f.palavras() != null) {
            partes.add("palavras \"" + f.palavras() + "\"");
        }
        if (f.textoIntegral() != null) {
            partes.add("texto do PDF \"" + f.textoIntegral() + "\"");
        }
        partes.add(f.situacao().descricao());
        return String.join(", ", partes);
    }

    private static TableColumn<Materia, String> coluna(String nome, double largura,
            java.util.function.Function<Materia, String> valor) {
        TableColumn<Materia, String> col = new TableColumn<>(nome);
        col.setPrefWidth(largura);
        if (!nome.equals("Ementa") && !nome.equals("Autores")) {
            col.setMinWidth(largura);
        }
        col.setSortable(false);
        col.setCellValueFactory(v -> new ReadOnlyStringWrapper(valor.apply(v.getValue())));
        return col;
    }

    // ------------------------------------------------------------------ filtros (pesquisa avançada)

    private void filtros() {
        FiltroDeMaterias a = filtro;
        ComboBox<String> exercicio = new ComboBox<>();
        exercicio.getItems().add("Todos");
        for (int ano = exercicioAtual; ano >= exercicioAtual - 15; ano--) {
            exercicio.getItems().add(String.valueOf(ano));
        }
        exercicio.setValue(a.exercicio() == null ? "Todos" : String.valueOf(a.exercicio()));
        TextField geralDe = numero(a.geralDe());
        TextField geralAte = numero(a.geralAte());
        TextField materiaDe = numero(a.materiaDe());
        TextField materiaAte = numero(a.materiaAte());
        List<TipoDeMateria> tipos = c.s.tipos().listar(c.sessao, true);
        FlowPane caixasTipos = new FlowPane(12, 8);
        Map<CheckBox, String> tipoPorCaixa = new LinkedHashMap<>();
        for (TipoDeMateria tp : tipos) {
            CheckBox cb = new CheckBox(tp.nome());
            cb.setSelected(a.tipoIds().contains(tp.id()));
            tipoPorCaixa.put(cb, tp.id());
            caixasTipos.getChildren().add(cb);
        }
        FlowPane caixasAutores = new FlowPane(12, 8);
        Map<CheckBox, String> autorPorCaixa = new LinkedHashMap<>();
        Runnable autoresDoAno = () -> {
            caixasAutores.getChildren().clear();
            autorPorCaixa.clear();
            if ("Todos".equals(exercicio.getValue())) {
                caixasAutores.getChildren().add(Ui.texto("Escolha um exercício para filtrar por autor (os autores são "
                        + "cadastrados por ano), ou procure o nome nas palavras.", "dica"));
                return;
            }
            for (Autor au : c.s.autores().listar(c.sessao, Integer.parseInt(exercicio.getValue()), true)) {
                CheckBox cb = new CheckBox(au.nome());
                cb.setSelected(a.autorIds().contains(au.id()));
                autorPorCaixa.put(cb, au.id());
                caixasAutores.getChildren().add(cb);
            }
        };
        exercicio.setOnAction(e -> autoresDoAno.run());
        autoresDoAno.run();
        DatePicker de = Dialogos.data(a.dataDe());
        DatePicker ate = Dialogos.data(a.dataAte());
        TextField palavras = new TextField(a.palavras() == null ? "" : a.palavras());
        TextField texto = new TextField(a.textoIntegral() == null ? "" : a.textoIntegral());
        ComboBox<SituacaoNaPesquisa> situacao = new ComboBox<>();
        situacao.getItems().setAll(SituacaoNaPesquisa.values());
        situacao.setValue(a.situacao());
        situacao.setConverter(conversor(SituacaoNaPesquisa::descricao));
        ComboBox<String> corrigidas = triplo("Todas", "Só corrigidas", "Só nunca corrigidas", a.comCorrecao());
        ComboBox<String> assinadas = triplo("Todas", "Só com PDF assinado", "Só sem assinatura", a.comAssinatura());
        ComboBox<OrdemDaPesquisa> ordem = new ComboBox<>();
        ordem.getItems().setAll(OrdemDaPesquisa.values());
        ordem.setValue(a.ordem());
        ordem.setConverter(conversor(OrdemDaPesquisa::descricao));
        Map<CheckBox, String> usuarioPorCaixa = new LinkedHashMap<>();
        FlowPane caixasUsuarios = new FlowPane(12, 8);
        if (c.sessao.papel().gestor()) {
            for (Usuario u : c.s.identidade().listar(c.sessao)) {
                CheckBox cb = new CheckBox(u.nome() + " (" + u.login() + ")");
                cb.setSelected(a.protocoladoPor().contains(u.id()));
                usuarioPorCaixa.put(cb, u.id());
                caixasUsuarios.getChildren().add(cb);
            }
        }
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(12);
        int i = 0;
        g.addRow(i++, rot("Exercício"), exercicio);
        g.addRow(i++, rot("Protocolo geral"), intervalo(geralDe, geralAte));
        g.addRow(i++, rot("Número da matéria"), intervalo(materiaDe, materiaAte));
        g.addRow(i++, rot("Data oficial"), new HBox(8, de, new Label("até"), ate));
        g.addRow(i++, rot("Palavras da ementa"), palavras);
        g.addRow(i++, rot("Palavras no texto do PDF"), texto);
        g.addRow(i++, rot("Situação"), situacao);
        g.addRow(i++, rot("Correção"), corrigidas);
        g.addRow(i++, rot("Assinatura"), assinadas);
        g.addRow(i++, rot("Ordem"), ordem);
        VBox corpo = new VBox(14, g, rotulado("Tipos (nenhum marcado = todos)", caixasTipos),
                rotulado("Autores (nenhum marcado = todos)", caixasAutores));
        if (c.sessao.papel().gestor()) {
            corpo.getChildren().add(rotulado("Protocoladas por (nenhum marcado = qualquer usuário)", caixasUsuarios));
        }
        javafx.scene.control.ScrollPane rolagem = new javafx.scene.control.ScrollPane(corpo);
        rolagem.setFitToWidth(true);
        rolagem.setPrefViewportHeight(520);
        Optional<FiltroDeMaterias> novo = Dialogos.formulario(c, "Filtros da pesquisa", rolagem, "Pesquisar", () -> {
            FiltroDeMaterias.Construtor f = new FiltroDeMaterias.Construtor();
            f.exercicio("Todos".equals(exercicio.getValue()) ? null : Integer.valueOf(exercicio.getValue()));
            f.geral(inteiro(geralDe), inteiro(geralAte));
            f.materia(inteiro(materiaDe), inteiro(materiaAte));
            f.tipos(marcados(tipoPorCaixa));
            f.autores(marcados(autorPorCaixa));
            f.periodo(de.getValue(), ate.getValue());
            f.palavras(palavras.getText().isBlank() ? null : palavras.getText().strip());
            String txt = texto.getText().isBlank() ? null : texto.getText().strip();
            if (txt != null) {
                while (c.s.pesquisa().lerPendentes(c.sessao, 50) > 0) {
                    // texto dos PDFs antigos, só na primeira vez
                }
            }
            f.textoIntegral(txt);
            f.situacao(situacao.getValue());
            f.comCorrecao(simNao(corrigidas));
            f.comAssinatura(simNao(assinadas));
            f.ordem(ordem.getValue());
            f.protocoladoPor(marcados(usuarioPorCaixa));
            return f.montar();
        });
        novo.ifPresent(f -> {
            filtro = f;
            pagina = 1;
            pesquisar();
        });
    }

    private static Label rot(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("rotulo");
        return l;
    }

    private static Node rotulado(String t, Node n) {
        return new VBox(6, rot(t), n);
    }

    private static TextField numero(Integer v) {
        TextField t = new TextField(v == null ? "" : String.valueOf(v));
        t.setPrefColumnCount(5);
        return t;
    }

    private static Node intervalo(TextField de, TextField ate) {
        HBox h = new HBox(8, de, new Label("até"), ate);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private static Integer inteiro(TextField t) {
        String s = t.getText().strip();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(s);
        } catch (NumberFormatException e) {
            throw new gestormaterias.dominio.ErroDeDominio("número inválido: " + s);
        }
    }

    private static Set<String> marcados(Map<CheckBox, String> m) {
        return m.entrySet().stream().filter(e -> e.getKey().isSelected()).map(Map.Entry::getValue)
                .collect(Collectors.toSet());
    }

    private static ComboBox<String> triplo(String todos, String sim, String nao, Boolean atual) {
        ComboBox<String> cb = new ComboBox<>();
        cb.getItems().setAll(todos, sim, nao);
        cb.setValue(atual == null ? todos : atual ? sim : nao);
        return cb;
    }

    private static Boolean simNao(ComboBox<String> cb) {
        int i = cb.getSelectionModel().getSelectedIndex();
        return i <= 0 ? null : i == 1;
    }

    static <T> javafx.util.StringConverter<T> conversor(java.util.function.Function<T, String> f) {
        return new javafx.util.StringConverter<>() {
            @Override
            public String toString(T v) {
                return v == null ? "" : Ui.maiuscula(f.apply(v));
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    // ------------------------------------------------------------------ detalhe da matéria

    private record Detalhe(Materia materia, Map<String, Documento> documentos, Optional<TextoDoPdf> texto,
            gestormaterias.aplicacao.externa.ServicoDeCopiaExterna.CopiaExterna copia, List<EventoDeAuditoria> auditoria) {
    }

    void detalhe(String materiaId) {
        raiz.getChildren().setAll(Aplicativo.carregando("Abrindo a matéria…"));
        Ui.emSegundoPlano(() -> {
            Materia m = c.s.materias().buscar(c.sessao, materiaId).orElseThrow();
            Map<String, Documento> docs = new HashMap<>();
            for (VersaoDaMateria v : m.versoes()) {
                if (v.documentoOriginal() != null) {
                    c.s.rascunhos().documento(c.sessao, v.documentoOriginal()).ifPresent(d -> docs.put(d.hash(), d));
                }
            }
            return new Detalhe(m, docs, c.s.pesquisa().textoDaMateria(c.sessao, m.id()),
                    c.s.copiaExterna().consultar(c.sessao, m.id()), c.sessao.papel().gestor()
                            ? c.s.auditoria().listar(c.sessao, FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA, m.id()))
                            : List.of());
        }, this::mostrarDetalhe, e -> {
            pesquisar();
            mostrarErro(e);
        });
    }

    private void mostrarDetalhe(Detalhe d) {
        Materia m = d.materia();
        VersaoDaMateria v = m.vigente();
        boolean cancelada = m.estado() == EstadoMateria.CANCELADA;
        Button voltar = Ui.botao("‹ Voltar ao resultado", this::pesquisar, "leve");
        Label numero = new Label(v.identificacao());
        numero.getStyleClass().add("numero-grande");
        HBox titulo = new HBox(12, numero, Ui.pilula(cancelada ? "Cancelada" : "Protocolada", cancelada ? "erro" : "ok"));
        titulo.setAlignment(Pos.CENTER_LEFT);
        HBox acoes = new HBox(10);
        if (v.documentoProtocolado() != null) {
            acoes.getChildren().add(Ui.primario(v.formaDeEntrega() == gestormaterias.dominio.selo.FormaDeEntrega.SELO
                    ? "Abrir o PDF com selo" : "Abrir o comprovante", () -> abrir(v.documentoProtocolado())));
        }
        if (v.documentoOriginal() != null) {
            acoes.getChildren().add(Ui.botao("Abrir o PDF original", () -> abrir(v.documentoOriginal()), "leve"));
        }
        if (!cancelada && c.s.identidade().pode(c.sessao, Permissao.CORRIGIR)) {
            acoes.getChildren().add(Ui.botao("Corrigir", () -> corrigir(m, d.documentos()), "leve"));
        }
        if (!cancelada && c.s.identidade().pode(c.sessao, Permissao.CANCELAR)) {
            acoes.getChildren().add(Ui.botao("Cancelar a matéria", () -> cancelar(m), "leve", "perigo-texto"));
        }
        VBox v1 = new VBox(16, voltar, titulo, acoes);
        m.canceladaEm().ifPresent(em -> v1.getChildren().add(Ui.aviso(Ui.Nivel.ERRO, "Cancelada em " + c.dataHora(em)
                + ".", "Motivo: " + m.motivoCancelamento().orElse(""))));

        // cópia externa
        String copia = d.copia().situacao().map(sc -> sc.estado().descricao() + sc.detalheOpcional().map(x -> " — " + x)
                .orElse("")).orElse("ainda não processada");
        HBox linhaCopia = new HBox(10, Ui.texto("Cópia para a pasta externa: " + copia, "texto2"));
        linhaCopia.setAlignment(Pos.CENTER_LEFT);
        if (d.copia().situacao().map(sc -> sc.estado() == EstadoDaCopia.CONFLITO).orElse(false)
                && c.s.identidade().pode(c.sessao, Permissao.EXPORTAR)) {
            linhaCopia.getChildren().add(Ui.botao("Restaurar a cópia", () -> Ui.emSegundoPlano(
                    () -> c.s.copiaExterna().restaurar(c.sessao, m.id()), x -> detalhe(m.id()), this::mostrarErro), "leve"));
        }
        v1.getChildren().add(linhaCopia);
        d.texto().ifPresent(tx -> v1.getChildren().add(Ui.texto("Texto para a pesquisa: " + tx.descricao(), "dica")));

        // versões, da mais nova para a mais antiga
        for (VersaoDaMateria ve : m.versoes().reversed()) {
            v1.getChildren().add(versao(ve, ve == v, d.documentos()));
        }
        if (!d.auditoria().isEmpty()) {
            TitledPane aud = new TitledPane("Auditoria desta matéria (" + d.auditoria().size() + ")",
                    auditoria(c, d.auditoria()));
            aud.setExpanded(false);
            v1.getChildren().add(aud);
        }
        raiz.getChildren().setAll(v1);
    }

    private Node versao(VersaoDaMateria v, boolean vigente, Map<String, Documento> docs) {
        GridPane g = new GridPane();
        g.setHgap(20);
        g.setVgap(8);
        int i = 0;
        if (v.versao() > 1) {
            linha(g, i++, "Campos corrigidos", v.camposAlterados().stream().map(CampoCorrigivel::descricao)
                    .collect(Collectors.joining(", ")));
            linha(g, i++, "Motivo", v.motivoDaCorrecao().orElse(""));
        }
        linha(g, i++, "Identificação", v.identificacao() + " · protocolo geral " + v.protocoloGeral());
        linha(g, i++, "Tipo", v.tipoNome());
        linha(g, i++, "Data oficial", c.dataHora(v.dataOficial()));
        linha(g, i++, "Autores", v.autores().stream().map(AutorDaVersao::nome).collect(Collectors.joining("; ")));
        linha(g, i++, "Ementa", v.ementa());
        if (v.documentoOriginal() != null) {
            Documento doc = docs.get(v.documentoOriginal());
            linha(g, i++, "PDF original", v.nomeArquivoOriginal() + (doc == null ? "" : " (" + doc.resumo() + ")"));
        } else {
            linha(g, i++, "PDF original", "protocolada sem PDF, antes do módulo de PDF");
        }
        if (v.documentoProtocolado() != null) {
            linha(g, i++, "Entrega", v.formaDeEntrega().descricao());
            if (v.selo() != null) {
                linha(g, i++, "Selo", v.selo().descricao());
            }
        }
        String titulo = "Versão " + v.versao() + (vigente ? " (vigente)" : "") + " · registrada em " + c.dataHora(v.criadaEm());
        VBox cartao = Ui.cartao(Ui.texto(titulo, "subtitulo"), g);
        if (!vigente && v.documentoProtocolado() != null) {
            cartao.getChildren().add(Ui.botao("Abrir o PDF desta versão", () -> abrir(v.documentoProtocolado()), "leve"));
        }
        return cartao;
    }

    static void linha(GridPane g, int i, String rotulo, String valor) {
        Label r = Ui.texto(rotulo, "dica");
        r.setMinWidth(150);
        Label v = Ui.texto(valor, "texto2");
        v.setMaxWidth(760);
        g.add(r, 0, i);
        g.add(v, 1, i);
    }

    private void abrir(String hash) {
        Ui.emSegundoPlano(() -> c.s.rascunhos().caminhoDoPdf(c.sessao, hash), c::abrir, this::mostrarErro);
    }

    /** Lista de eventos de auditoria, do mais recente para o mais antigo. */
    static Node auditoria(Contexto c, List<EventoDeAuditoria> eventos) {
        VBox v = new VBox(10);
        if (eventos.isEmpty()) {
            v.getChildren().add(Ui.texto("Nenhum registro.", "dica"));
        }
        for (EventoDeAuditoria e : eventos) {
            VBox item = new VBox(2, Ui.texto(c.s.calendario().local(e.ocorridoEm()).format(
                    java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss")) + " · "
                    + e.usuario().orElse("(sistema)") + " · " + Ui.maiuscula(e.acao().descricao()), "rotulo"));
            if (!e.antes().isEmpty()) {
                item.getChildren().add(Ui.texto("antes: " + detalhes(e.antes()), "dica"));
            }
            if (!e.depois().isEmpty()) {
                item.getChildren().add(Ui.texto("depois: " + detalhes(e.depois()), "dica"));
            }
            e.motivoInformado().ifPresent(mo -> item.getChildren().add(Ui.texto("motivo: " + mo, "dica")));
            v.getChildren().add(item);
        }
        return v;
    }

    private static String detalhes(Map<String, String> m) {
        return m.entrySet().stream().map(e -> e.getKey() + " = " + (e.getValue() == null ? "—" : e.getValue()))
                .collect(Collectors.joining(" · "));
    }

    // ------------------------------------------------------------------ cancelar

    private void cancelar(Materia m) {
        TextArea motivo = new TextArea();
        motivo.setPrefRowCount(3);
        motivo.setWrapText(true);
        Node explicacao = new VBox(12, Ui.aviso(Ui.Nivel.ATENCAO, "O cancelamento é definitivo.", "Cancelar "
                + m.vigente().identificacao() + " libera os dois números: o próximo protocolo usa o menor número livre. Não há reativação; "
                + "o PDF pode ser importado de novo como nova matéria."), Ui.campo("Motivo (obrigatório)", motivo, null));
        Dialogos.comSenha(c, "Cancelar " + m.vigente().identificacao(), explicacao, "Cancelar a matéria",
                senha -> c.s.materias().cancelar(c.sessao, senha, m.id(), motivo.getText()))
                .ifPresent(x -> detalhe(m.id()));
    }

    // ------------------------------------------------------------------ corrigir

    private void corrigir(Materia m, Map<String, Documento> docs) {
        VersaoDaMateria v = m.vigente();
        List<TipoDeMateria> tipos = c.s.tipos().listar(c.sessao, false);
        List<Autor> autores = c.s.autores().listar(c.sessao, v.exercicio(), true);
        boolean podeEscolherNumero = c.s.identidade().pode(c.sessao, Permissao.REUTILIZAR_NUMEROS);

        TextArea motivo = new TextArea();
        motivo.setPrefRowCount(2);
        motivo.setWrapText(true);
        TextArea ementa = new TextArea(v.ementa());
        ementa.setPrefRowCount(3);
        ementa.setWrapText(true);
        ComboBox<TipoDeMateria> tipo = new ComboBox<>();
        tipo.getItems().setAll(tipos);
        tipo.setConverter(conversor(TipoDeMateria::nome));
        tipos.stream().filter(t -> t.id().equals(v.tipoId())).findFirst().ifPresent(tipo::setValue);
        TextField numMateria = new TextField(String.valueOf(v.numeroMateria()));
        numMateria.setPrefColumnCount(6);
        TextField numGeral = new TextField(String.valueOf(v.numeroGeral()));
        numGeral.setPrefColumnCount(6);
        Label dicaTipo = Ui.texto("", "dica");
        tipo.setOnAction(e -> {
            boolean trocou = tipo.getValue() != null && !tipo.getValue().id().equals(v.tipoId());
            dicaTipo.setText(trocou ? "No novo tipo, a matéria recebe o próximo número automático, a menos que você "
                    + "informe outro." : "");
            numMateria.setText(trocou ? "" : String.valueOf(v.numeroMateria()));
        });
        Map<String, String> nomes = new HashMap<>();
        v.autores().forEach(a -> nomes.put(a.autorId(), a.nome()));
        EscolhaDeAutores escolha = new EscolhaDeAutores(autores.stream().filter(Autor::ativo).toList(),
                v.autores().stream().map(AutorDaVersao::autorId).toList(), nomes);
        LocalDateTime local = c.s.calendario().local(v.dataOficial());
        DatePicker dia = Dialogos.data(local.toLocalDate());
        TextField hora = new TextField(local.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
        hora.setPrefColumnCount(5);
        Path[] novoPdf = new Path[1];
        Label pdfEscolhido = Ui.texto(v.pdfOriginal().isPresent() ? "Atual: " + v.nomeArquivoOriginal() : "Sem PDF",
                "dica");
        Button trocarPdf = Ui.botao("Substituir o PDF original…", () -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf", "*.PDF"));
            java.io.File f = fc.showOpenDialog(c.palco);
            if (f != null) {
                novoPdf[0] = f.toPath();
                pdfEscolhido.setText("Novo: " + f.getName() + " (o selo será aplicado na posição atual)");
            }
        }, "leve");

        VBox form = new VBox(16);
        form.getChildren().addAll(
                Ui.campo("Motivo da correção (obrigatório)", motivo, "Fica registrado na versão e na auditoria."),
                Ui.campo("Ementa", ementa, null),
                Ui.campo("Tipo", new VBox(4, tipo, dicaTipo), null));
        if (podeEscolherNumero) {
            form.getChildren().add(Ui.campo("Números", new HBox(16,
                    new VBox(4, rot("Da matéria"), numMateria), new VBox(4, rot("Protocolo geral"), numGeral)),
                    "Escolher um número manualmente é reutilização: fica registrado."));
        }
        form.getChildren().addAll(Ui.campo("Autores", escolha.raiz(), "O primeiro é o principal."),
                Ui.campo("Data oficial", new HBox(8, dia, hora), "dd/mm/aaaa e hh:mm"),
                Ui.campo("PDF original", new VBox(6, pdfEscolhido, trocarPdf), null));

        // selo: só se o PDF original aceita selo
        Documento docOriginal = v.documentoOriginal() == null ? null : docs.get(v.documentoOriginal());
        EditorDoSelo[] editor = new EditorDoSelo[1];
        ConfiguracaoDoSelo[] seloNovo = new ConfiguracaoDoSelo[1];
        if (docOriginal != null && gestormaterias.aplicacao.documentos.RecepcaoDePdf.impedimento(docOriginal).isEmpty()) {
            ConfiguracaoDoSelo atual = v.selo() != null ? v.selo() : ConfiguracaoDoSelo.PADRAO;
            CheckBox mudarSelo = new CheckBox("Corrigir o selo (modelo ou posição)");
            VBox caixaSelo = new VBox();
            mudarSelo.selectedProperty().addListener((o, a, n) -> {
                if (n && editor[0] == null) {
                    editor[0] = new EditorDoSelo(c, atual, docOriginal.paginas(),
                            p -> c.s.rascunhos().desenharDocumento(c.sessao, docOriginal.hash(), p, 110f),
                            cfg -> seloNovo[0] = cfg);
                    caixaSelo.getChildren().setAll(Ui.cartao(editor[0].raiz()));
                }
                caixaSelo.setVisible(n);
                caixaSelo.setManaged(n);
            });
            form.getChildren().add(Ui.campo("Selo", new VBox(10, Ui.texto("Atual: " + (v.selo() != null
                    ? atual.descricao() : "nenhum"), "dica"), mudarSelo, caixaSelo), null));
        }

        VBox erro = new VBox();
        Button corrigir = Ui.primario("Corrigir…", () -> {
            erro.getChildren().clear();
            Correcao.Builder cb;
            try {
                cb = Correcao.motivo(motivo.getText());
                if (!ementa.getText().strip().equals(v.ementa())) {
                    cb.ementa(ementa.getText().strip());
                }
                if (tipo.getValue() != null && !tipo.getValue().id().equals(v.tipoId())) {
                    cb.tipo(tipo.getValue().id());
                }
                if (podeEscolherNumero) {
                    Integer nm = inteiro(numMateria);
                    boolean trocouTipo = tipo.getValue() != null && !tipo.getValue().id().equals(v.tipoId());
                    if (nm != null && (trocouTipo || nm != v.numeroMateria())) {
                        cb.numeroMateria(nm);
                    }
                    Integer ng = inteiro(numGeral);
                    if (ng != null && ng != v.numeroGeral()) {
                        cb.numeroGeral(ng);
                    }
                }
                if (!escolha.escolhidos().equals(v.autores().stream().map(AutorDaVersao::autorId).toList())) {
                    cb.autores(escolha.escolhidos());
                }
                LocalTime h = LocalTime.parse(hora.getText().strip());
                LocalDate dt = dia.getValue();
                if (dt == null) {
                    throw new gestormaterias.dominio.ErroDeDominio("informe a data oficial");
                }
                LocalDateTime nova = LocalDateTime.of(dt, h);
                if (!nova.equals(local.withSecond(0).withNano(0))) { // a tela mostra minutos
                    cb.dataOficial(nova.atZone(c.s.calendario().fuso()).toInstant());
                }
                if (novoPdf[0] != null) {
                    cb.pdfOriginal(novoPdf[0]);
                }
                if (seloNovo[0] != null) {
                    cb.selo(seloNovo[0]);
                }
            } catch (RuntimeException e) {
                erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, e instanceof java.time.format.DateTimeParseException
                        ? "Hora inválida: use hh:mm." : c.falha(e)));
                return;
            }
            confirmarCorrecao(m, cb);
        });
        HBox botoes = new HBox(12, corrigir, Ui.botao("Desistir", () -> detalhe(m.id()), "leve"));
        raiz.getChildren().setAll(Ui.botao("‹ Voltar à matéria", () -> detalhe(m.id()), "leve"),
                new VBox(4, Ui.titulo("Corrigir " + v.identificacao()), Ui.texto("Só os campos alterados entram na "
                        + "nova versão. A versão atual continua guardada no histórico.", "texto2")),
                Ui.cartao(form), erro, botoes);
    }

    private void confirmarCorrecao(Materia m, Correcao.Builder cb) {
        Dialogos.comSenha(c, "Confirmar a correção", Ui.texto("A correção cria a versão " + (m.vigente().versao() + 1)
                + " de " + m.vigente().identificacao() + ".", "texto2"), "Corrigir", senha -> {
                    Set<String> conferidas = new HashSet<>();
                    SobreposicaoDoSelo sobreposicao = null;
                    while (true) {
                        try {
                            return c.s.materias().corrigir(c.sessao, senha, m.id(), cb.montar(), sobreposicao);
                        } catch (SemelhancasAConfirmar e) {
                            if (!confirmarSemelhancas(e)) {
                                throw new gestormaterias.dominio.ErroDeDominio("correção não feita: as ementas "
                                        + "semelhantes não foram confirmadas");
                            }
                            e.semelhancas().forEach(x -> conferidas.add(x.materiaId()));
                            e.leis().forEach(x -> conferidas.add(x.leiId()));
                            cb.semelhancasConfirmadas(conferidas);
                        } catch (SobreposicaoAConfirmar e) {
                            if (!Dialogos.confirmar(c, "Possível sobreposição do selo",
                                    Ui.texto(Ui.maiuscula(e.getMessage()) + ". Volte para ajustar o selo ou confirme "
                                            + "somente após conferir o documento.", "texto2"), "Conferi, corrigir mesmo assim")) {
                                throw new gestormaterias.dominio.ErroDeDominio("correção não feita: ajuste a posição do selo");
                            }
                            sobreposicao = e.sobreposicao();
                        }
                    }
                }).ifPresent(nova -> detalhe(nova.id()));
    }

    private boolean confirmarSemelhancas(SemelhancasAConfirmar e) {
        VBox lista = new VBox(10);
        e.semelhancas().forEach(x -> lista.getChildren().add(new VBox(2, Ui.texto(x.nota() + " · " + x.identificacao()
                + " (protocolo geral " + x.protocoloGeral() + ")", "rotulo"), Ui.texto(x.ementa(), "texto2"))));
        e.leis().forEach(x -> lista.getChildren().add(new VBox(2, Ui.texto(x.nota() + " · " + x.identificacao()
                + " — " + x.situacao(), "rotulo"), Ui.texto(x.ementa(), "texto2"))));
        return Dialogos.confirmar(c, "Ementas semelhantes", new VBox(10, Ui.texto(Ui.maiuscula(e.getMessage()) + ". "
                + "A nota vai de 0 a 100 e não é probabilidade.", "texto2"), lista), "Conferi, seguir");
    }

    // ------------------------------------------------------------------ numeração

    private void numeracao() {
        ComboBox<Integer> ano = new ComboBox<>();
        for (int a = exercicioAtual; a >= exercicioAtual - 15; a--) {
            ano.getItems().add(a);
        }
        ano.setValue(exercicioAtual);
        VBox corpo = new VBox(12);
        Runnable carregar = () -> {
            int ex = ano.getValue();
            corpo.getChildren().setAll(Aplicativo.carregando("Lendo a numeração…"));
            Ui.emSegundoPlano(() -> {
                List<Object[]> linhas = new ArrayList<>();
                linhas.add(new Object[] {"Protocolo geral", c.s.numeracao().consultar(c.sessao, Escopo.geral(ex)), null});
                for (TipoDeMateria tp : c.s.tipos().listar(c.sessao, true)) {
                    Sequencia seq = c.s.numeracao().consultar(c.sessao, Escopo.materia(ex, tp.id()));
                    if (seq.maiorAtribuido() > 0 || !seq.atribuicoes().isEmpty()) {
                        linhas.add(new Object[] {tp.nome(), seq, tp.sigla().orElse(null)});
                    }
                }
                return linhas;
            }, linhas -> {
                corpo.getChildren().clear();
                for (Object[] l : linhas) {
                    corpo.getChildren().add(sequencia((String) l[0], (Sequencia) l[1], (String) l[2]));
                }
            }, e -> corpo.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
        };
        ano.setOnAction(e -> carregar.run());
        carregar.run();
        raiz.getChildren().setAll(Ui.botao("‹ Voltar à pesquisa", this::pesquisar, "leve"),
                Ui.titulo("Numeração"), Ui.campo("Exercício", ano, null), corpo);
    }

    private Node sequencia(String rotulo, Sequencia seq, String sigla) {
        int ex = seq.escopo().exercicio();
        List<Integer> livres = seq.numerosLivresParaReuso();
        GridPane g = new GridPane();
        g.setHgap(20);
        g.setVgap(6);
        linha(g, 0, "Maior atribuído", seq.maiorAtribuido() == 0 ? "—" : FormatoNumero.formatar(seq.maiorAtribuido(), ex, sigla));
        linha(g, 1, "Próximo automático", FormatoNumero.formatar(seq.proximoAutomatico(), ex, sigla));
        linha(g, 2, "Livres (o menor é o próximo)", livres.isEmpty() ? "nenhum"
                : livres.stream().map(String::valueOf).collect(Collectors.joining(", ")));
        TextField numero = new TextField();
        numero.setPromptText("número");
        numero.setPrefColumnCount(6);
        VBox historico = new VBox(4);
        Button ver = Ui.botao("Ver o histórico", () -> {
            historico.getChildren().clear();
            Integer n;
            try {
                n = inteiro(numero);
            } catch (RuntimeException e) {
                historico.getChildren().add(Ui.texto(c.falha(e), "dica"));
                return;
            }
            if (n == null) {
                return;
            }
            List<Atribuicao> h = seq.historico(n);
            if (h.isEmpty()) {
                historico.getChildren().add(Ui.texto("Nenhum registro para " + FormatoNumero.formatar(n, ex, sigla) + ".",
                        "dica"));
            }
            for (Atribuicao a : h) {
                historico.getChildren().add(Ui.texto(a.estado() + " · " + a.origem() + " · reservado " + c.dataHora(a.reservadaEm())
                        + a.confirmadaEm().map(x -> " · confirmado " + c.dataHora(x)).orElse("")
                        + a.encerradaEm().map(x -> " · encerrado " + c.dataHora(x)).orElse("")
                        + a.motivo().map(x -> " · motivo: " + x).orElse("")
                        + a.motivoEncerramento().map(x -> " · motivo do encerramento: " + x).orElse(""), "texto2"));
            }
        }, "leve");
        numero.setOnAction(e -> ver.fire());
        HBox h = new HBox(8, numero, ver);
        h.setAlignment(Pos.CENTER_LEFT);
        return Ui.cartao(Ui.texto(rotulo, "subtitulo"), g, h, historico);
    }
}
