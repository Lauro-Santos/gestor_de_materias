package gestormaterias.apresentacao;

import gestormaterias.aplicacao.acervo.ServicoDeAcervo;
import gestormaterias.dominio.acervo.DadosDaLei;
import gestormaterias.dominio.acervo.FiltroDeLeis;
import gestormaterias.dominio.acervo.Lei;
import gestormaterias.dominio.acervo.SituacaoDaLei;
import gestormaterias.dominio.acervo.TipoNormativo;
import gestormaterias.dominio.identidade.Permissao;
import java.nio.file.Path;
import java.util.Optional;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * Acervo de leis (§9): local, colocado à mão (uma a uma ou por planilha), com PDF opcional. As leis
 * não são matérias protocoladas: servem à pesquisa e ao alerta de leis semelhantes.
 */
final class TelaAcervo {

    private final Contexto c;
    private final VBox raiz = new VBox(18);
    private final boolean podeGerir;
    private FiltroDeLeis filtro = FiltroDeLeis.TODAS;
    private int pagina = 1;
    private final TextField palavras = new TextField();
    private final ComboBox<TipoNormativo> tipo = new ComboBox<>();
    private final ComboBox<SituacaoDaLei> situacao = new ComboBox<>();
    private final TextField anoDe = new TextField();
    private final TextField anoAte = new TextField();
    private final CheckBox noTexto = new CheckBox("Também no texto do PDF");

    TelaAcervo(Contexto c) {
        this.c = c;
        this.podeGerir = c.s.identidade().pode(c.sessao, Permissao.GERIR_ACERVO);
    }

    Node raiz() {
        raiz.setPadding(new Insets(28, 32, 28, 32));
        palavras.setPromptText("Palavras da ementa");
        palavras.setAccessibleText("Palavras da ementa");
        HBox.setHgrow(palavras, Priority.ALWAYS);
        palavras.setOnAction(e -> aplicar());
        tipo.getItems().add(null);
        tipo.getItems().addAll(TipoNormativo.values());
        tipo.setConverter(TelaMaterias.conversor(TipoNormativo::nome));
        tipo.setPromptText("Todos os tipos");
        tipo.setAccessibleText("Tipo");
        situacao.getItems().add(null);
        situacao.getItems().addAll(SituacaoDaLei.values());
        situacao.setConverter(TelaMaterias.conversor(SituacaoDaLei::descricao));
        situacao.setPromptText("Todas as situações");
        situacao.setAccessibleText("Situação");
        anoDe.setPromptText("ano de");
        anoDe.setPrefColumnCount(5);
        anoAte.setPromptText("até");
        anoAte.setPrefColumnCount(5);
        noTexto.setSelected(true);
        listar();
        return raiz;
    }

    private Node cabecalho(int quantidade) {
        Button novo = Ui.primario("Cadastrar lei", () -> editar(null));
        Button planilha = Ui.botao("Importar planilha…", this::importar, "leve");
        HBox topo = new HBox(10, new VBox(4, Ui.titulo("Acervo de leis"), Ui.texto(quantidade + (quantidade == 1
                ? " lei" : " leis") + " · local, colocado à mão · não são matérias protocoladas", "texto2")),
                Ui.espaco(), planilha, novo);
        topo.setAlignment(Pos.CENTER_LEFT);
        novo.setVisible(podeGerir);
        planilha.setVisible(podeGerir);
        HBox filtros = new HBox(10, palavras, tipo, situacao, anoDe, anoAte, Ui.primario("Pesquisar", this::aplicar));
        filtros.setAlignment(Pos.CENTER_LEFT);
        return new VBox(12, topo, filtros, noTexto);
    }

    private void aplicar() {
        try {
            filtro = new FiltroDeLeis(palavras.getText().isBlank() ? null : palavras.getText().strip(),
                    noTexto.isSelected(), tipo.getValue(), null, ano(anoDe), ano(anoAte), situacao.getValue());
        } catch (RuntimeException e) {
            raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
            return;
        }
        pagina = 1;
        listar();
    }

    private static Integer ano(TextField t) {
        String s = t.getText().strip();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(s);
        } catch (NumberFormatException e) {
            throw new gestormaterias.dominio.ErroDeDominio("ano inválido: " + s);
        }
    }

    private record Lista(int quantidade, ServicoDeAcervo.Pagina pagina) {
    }

    void listar() {
        Ui.emSegundoPlano(() -> new Lista(c.s.acervo().quantidade(c.sessao),
                c.s.acervo().pesquisar(c.sessao, filtro, pagina)), this::mostrar,
                e -> raiz.getChildren().setAll(cabecalho(0), Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    private void mostrar(Lista l) {
        ServicoDeAcervo.Pagina p = l.pagina();
        TableView<Lei> t = new TableView<>();
        t.setPlaceholder(new Label(l.quantidade() == 0 ? "O acervo está vazio. Cadastre leis uma a uma ou importe "
                + "uma planilha." : "Nenhuma lei encontrada."));
        t.getColumns().add(col("Lei", 220, Lei::identificacao));
        TableColumn<Lei, String> ementa = col("Ementa", 460, x -> x.dados().ementa()
                + p.trecho(x.id()).map(tr -> "\n… " + tr).orElse(""));
        ementa.setCellFactory(col -> new javafx.scene.control.TableCell<>() {
            private final Label lb = new Label();

            {
                lb.setWrapText(true);
                lb.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                lb.prefWidthProperty().bind(widthProperty().subtract(16));
            }

            @Override
            protected void updateItem(String item, boolean vazio) {
                super.updateItem(item, vazio);
                lb.setText(vazio ? null : item);
                setGraphic(vazio ? null : lb);
            }
        });
        t.getColumns().add(ementa);
        t.getColumns().add(col("Situação", 180, x -> Ui.maiuscula(x.dados().situacao().descricao())));
        t.getColumns().add(col("PDF", 70, x -> x.pdf().isPresent() ? "sim" : "—"));
        t.getItems().setAll(p.leis());
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        t.setPrefHeight(Math.max(240, 48 + 56 * p.leis().size()));
        t.setRowFactory(tv -> {
            javafx.scene.control.TableRow<Lei> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    ver(row.getItem().id());
                }
            });
            return row;
        });
        t.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && t.getSelectionModel().getSelectedItem() != null) {
                ver(t.getSelectionModel().getSelectedItem().id());
            }
        });
        Button ver = Ui.botao("Ver a lei", () -> ver(t.getSelectionModel().getSelectedItem().id()), "leve");
        ver.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
        Button anterior = Ui.botao("‹ Anterior", () -> {
            pagina--;
            listar();
        }, "leve");
        anterior.setDisable(p.pagina() <= 1);
        Button proxima = Ui.botao("Próxima ›", () -> {
            pagina++;
            listar();
        }, "leve");
        proxima.setDisable(p.pagina() >= p.paginas());
        HBox acoes = new HBox(10, ver, Ui.espaco(), Ui.texto(p.total() + (p.total() == 1 ? " lei" : " leis")
                + (p.total() > 0 ? " · página " + p.pagina() + " de " + p.paginas() : ""), "texto2"), anterior, proxima);
        acoes.setAlignment(Pos.CENTER_LEFT);
        raiz.getChildren().setAll(cabecalho(l.quantidade()), Ui.cartao(t, acoes));
    }

    private static TableColumn<Lei, String> col(String nome, double largura, java.util.function.Function<Lei, String> f) {
        TableColumn<Lei, String> col = new TableColumn<>(nome);
        col.setPrefWidth(largura);
        if (!nome.equals("Ementa")) {
            col.setMinWidth(largura);
        }
        col.setSortable(false);
        col.setCellValueFactory(v -> new ReadOnlyStringWrapper(f.apply(v.getValue())));
        return col;
    }

    // ------------------------------------------------------------------ uma lei

    private void ver(String id) {
        Ui.emSegundoPlano(() -> {
            Lei l = c.s.acervo().buscar(c.sessao, id).orElseThrow(() -> new gestormaterias.dominio.ErroDeDominio(
                    "a lei não está mais no acervo"));
            return new Object[] {l, c.s.acervo().textoDoPdf(c.sessao, id), c.s.acervo().caminhoDoPdf(c.sessao, id)};
        }, r -> mostrarLei((Lei) r[0], (Optional<?>) r[1], (Optional<?>) r[2]), e -> {
            listar();
            raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)));
        });
    }

    private void mostrarLei(Lei l, Optional<?> texto, Optional<?> caminho) {
        GridPane g = new GridPane();
        g.setHgap(20);
        g.setVgap(8);
        int[] i = {0};
        ServicoDeAcervo.descrever(l).forEach((k, v) -> {
            if (!k.equals("lei")) {
                TelaMaterias.linha(g, i[0]++, Ui.maiuscula(k), v);
            }
        });
        texto.ifPresent(tx -> TelaMaterias.linha(g, i[0]++, "Texto do PDF",
                ((gestormaterias.dominio.documentos.TextoDoPdf) tx).descricao()));
        TelaMaterias.linha(g, i[0]++, "Cadastrada em", c.dataHora(l.cadastradaEm()) + " · alterada em "
                + c.dataHora(l.alteradaEm()));
        HBox acoes = new HBox(10);
        caminho.ifPresent(p -> acoes.getChildren().add(Ui.primario("Abrir o PDF", () -> c.abrir((Path) p))));
        if (podeGerir) {
            acoes.getChildren().add(Ui.botao("Alterar os dados", () -> editar(l), "leve"));
            acoes.getChildren().add(Ui.botao(l.pdf().isPresent() ? "Trocar o PDF…" : "Anexar PDF…", () -> {
                Path pdf = escolherPdf();
                if (pdf != null) {
                    Ui.emSegundoPlano(() -> c.s.acervo().anexarPdf(c.sessao, l.id(), pdf), x -> ver(l.id()),
                            e -> raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
                }
            }, "leve"));
            if (l.pdf().isPresent()) {
                acoes.getChildren().add(Ui.botao("Retirar o PDF", () -> {
                    if (Dialogos.confirmar(c, "Retirar o PDF?", Ui.texto("O arquivo continua na guarda interna.",
                            "texto2"), "Retirar")) {
                        Ui.emSegundoPlano(() -> c.s.acervo().removerPdf(c.sessao, l.id()), x -> ver(l.id()),
                                e -> raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
                    }
                }, "leve"));
            }
            acoes.getChildren().add(Ui.espaco());
            acoes.getChildren().add(Ui.botao("Excluir do acervo", () -> {
                if (Dialogos.confirmar(c, "Excluir " + l.identificacao() + "?", Ui.texto("Os dados ficam na "
                        + "auditoria.", "texto2"), "Excluir")) {
                    Ui.emSegundoPlano(() -> {
                        c.s.acervo().excluir(c.sessao, l.id());
                        return Boolean.TRUE;
                    }, x -> listar(), e -> raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
                }
            }, "leve", "perigo-texto"));
        }
        acoes.setAlignment(Pos.CENTER_LEFT);
        raiz.getChildren().setAll(Ui.botao("‹ Voltar ao acervo", this::listar, "leve"),
                new VBox(4, Ui.titulo(l.identificacao()), Ui.texto("Lei do acervo — não é matéria protocolada.", "texto2")),
                acoes, Ui.cartao(g));
    }

    private Path escolherPdf() {
        FileChooser fc = new FileChooser();
        fc.setTitle("PDF da lei");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf", "*.PDF"));
        java.io.File f = fc.showOpenDialog(c.palco);
        return f == null ? null : f.toPath();
    }

    private void editar(Lei atual) {
        DadosDaLei a = atual == null ? null : atual.dados();
        TextField jurisdicao = new TextField(a != null ? a.jurisdicao()
                : c.s.acervo().jurisdicaoPadrao(c.sessao).orElse(""));
        ComboBox<TipoNormativo> tp = new ComboBox<>();
        tp.getItems().setAll(TipoNormativo.values());
        tp.setConverter(TelaMaterias.conversor(TipoNormativo::nome));
        tp.setValue(a == null ? TipoNormativo.LEI_ORDINARIA : a.tipo());
        TextField numero = new TextField(a == null ? "" : String.valueOf(a.numero()));
        numero.setPrefColumnCount(6);
        numero.setId("lei-numero");
        numero.setAccessibleText("Número da lei");
        TextField ano = new TextField(a == null ? "" : String.valueOf(a.ano()));
        ano.setPrefColumnCount(5);
        ano.setId("lei-ano");
        ano.setAccessibleText("Ano da lei");
        TextArea ementa = new TextArea(a == null ? "" : a.ementa());
        ementa.setId("lei-ementa");
        ementa.setPrefRowCount(3);
        ementa.setWrapText(true);
        DatePicker publicacao = Dialogos.data(a == null ? null : a.publicacao());
        ComboBox<SituacaoDaLei> sit = new ComboBox<>();
        sit.getItems().setAll(SituacaoDaLei.values());
        sit.setConverter(TelaMaterias.conversor(SituacaoDaLei::descricao));
        sit.setValue(a == null ? SituacaoDaLei.DESCONHECIDA : a.situacao());
        TextField nota = new TextField(a == null || a.notaDaSituacao() == null ? "" : a.notaDaSituacao());
        nota.setPromptText("ex.: revogada pela Lei nº 50/2020");
        TextField link = new TextField(a == null || a.link() == null ? "" : a.link());
        link.setPromptText("https://…");
        Path[] pdf = new Path[1];
        Label pdfEscolhido = Ui.texto("Sem PDF (opcional)", "dica");
        VBox corpo = new VBox(12, Ui.campo("Jurisdição", jurisdicao, "Vazio usa o município dos Dados da Câmara."),
                Ui.campo("Tipo", tp, null),
                Ui.campo("Número e ano", new HBox(8, numero, new Label("/"), ano), null),
                Ui.campo("Ementa", ementa, null),
                Ui.campo("Data de publicação (opcional)", publicacao, "dd/mm/aaaa"),
                Ui.campo("Situação", sit, null),
                Ui.campo("Observação da situação (opcional)", nota, null),
                Ui.campo("Link no portal oficial (opcional)", link, null));
        if (atual == null) {
            corpo.getChildren().add(Ui.campo("PDF da lei", new VBox(6, pdfEscolhido, Ui.botao("Escolher o PDF…", () -> {
                pdf[0] = escolherPdf();
                pdfEscolhido.setText(pdf[0] == null ? "Sem PDF (opcional)" : pdf[0].getFileName().toString());
            }, "leve")), null));
        }
        javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(corpo);
        rol.setFitToWidth(true);
        rol.setPrefViewportHeight(540);
        Dialogos.formulario(c, atual == null ? "Cadastrar lei" : "Alterar " + atual.identificacao(), rol, "Salvar", () -> {
            DadosDaLei d = new DadosDaLei(jurisdicao.getText().strip(), tp.getValue(), obrigatorio(numero, "número"),
                    obrigatorio(ano, "ano"), ementa.getText().strip(), publicacao.getValue(), sit.getValue(),
                    nota.getText().isBlank() ? null : nota.getText().strip(),
                    link.getText().isBlank() ? null : link.getText().strip());
            return atual == null ? c.s.acervo().cadastrar(c.sessao, d, pdf[0]) : c.s.acervo().alterar(c.sessao, atual.id(), d);
        }).ifPresent(x -> {
            if (atual == null) {
                listar();
            } else {
                ver(atual.id());
            }
        });
    }

    private static int obrigatorio(TextField t, String nome) {
        try {
            return Integer.parseInt(t.getText().strip());
        } catch (NumberFormatException e) {
            throw new gestormaterias.dominio.ErroDeDominio("informe o " + nome + " (só algarismos)");
        }
    }

    // ------------------------------------------------------------------ planilha

    private void importar() {
        Label explicacao = Ui.texto("A primeira linha tem os nomes das colunas, em qualquer ordem. Obrigatórias: tipo, "
                + "número, ano, ementa. Opcionais: publicação, situação, observação, link, jurisdição. Tipo: Lei, Lei "
                + "Complementar, Lei Orgânica, Emenda à Lei Orgânica, Decreto Legislativo, Resolução, Decreto (ou LO, "
                + "LC, LOM, ELOM, DL, RES, DEC). Número: 12, 1.234 ou 12/2020. Publicação: dd/mm/aaaa. Situação: "
                + "vigente, revogada, revogada em parte ou vazio. CSV: ponto e vírgula, vírgula ou tabulação.", "texto2");
        explicacao.setWrapText(true);
        Label exemplo = Ui.texto("tipo;número;ano;ementa;publicação;situação\nLei;12;2020;Dispõe sobre a coleta "
                + "seletiva de lixo.;10/03/2020;vigente", "mono");
        if (!Dialogos.confirmar(c, "Importar planilha de leis", new VBox(12, explicacao, exemplo,
                Ui.texto("Antes de gravar, você vê o que cada linha vai virar. Leis já cadastradas não são alteradas.",
                        "dica")), "Escolher a planilha…")) {
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Planilha de leis");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Planilha (XLSX ou CSV)", "*.xlsx", "*.csv",
                "*.XLSX", "*.CSV"));
        java.io.File f = fc.showOpenDialog(c.palco);
        if (f == null) {
            return;
        }
        Ui.emSegundoPlano(() -> c.s.acervo().prever(c.sessao, f.toPath()), this::previa,
                e -> raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    private void previa(ServicoDeAcervo.Previa p) {
        VBox corpo = new VBox(10);
        for (ServicoDeAcervo.Destino d : ServicoDeAcervo.Destino.values()) {
            long n = p.quantas(d);
            if (n > 0) {
                corpo.getChildren().add(Ui.texto(n + " · " + d.descricao(), "rotulo"));
            }
        }
        if (!p.colunasIgnoradas().isEmpty()) {
            corpo.getChildren().add(Ui.texto("Colunas não reconhecidas (ignoradas): " + String.join(", ",
                    p.colunasIgnoradas()), "dica"));
        }
        VBox problemas = new VBox(6);
        int mostradas = 0;
        for (ServicoDeAcervo.LinhaDaPrevia l : p.linhas()) {
            if (l.destino() == ServicoDeAcervo.Destino.ERRO || l.destino() == ServicoDeAcervo.Destino.DIVERGENTE) {
                if (mostradas++ == 50) {
                    problemas.getChildren().add(Ui.texto("… mais linhas com erro ou divergência.", "dica"));
                    break;
                }
                StringBuilder b = new StringBuilder("Linha " + l.linha() + ": " + (l.destino() == ServicoDeAcervo.Destino.ERRO
                        ? l.detalhe() : l.detalhe() + " já está no acervo com outros dados"));
                l.diferencas().forEach((campo, v) -> b.append("\n   ").append(campo).append(": no acervo \"").append(v[0])
                        .append("\"; na planilha \"").append(v[1]).append('"'));
                problemas.getChildren().add(Ui.texto(b.toString(), "texto2"));
            }
        }
        if (!problemas.getChildren().isEmpty()) {
            javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(problemas);
            rol.setFitToWidth(true);
            rol.setPrefViewportHeight(240);
            corpo.getChildren().add(rol);
        }
        long novas = p.quantas(ServicoDeAcervo.Destino.NOVA);
        if (novas == 0) {
            corpo.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "Nada a cadastrar.", "Nenhuma lei nova na planilha."));
            Dialogos.confirmar(c, "Prévia de " + p.arquivo(), corpo, "Fechar");
            return;
        }
        Dialogos.formulario(c, "Prévia de " + p.arquivo() + " (nada gravado ainda)", corpo, "Cadastrar " + novas
                + (novas == 1 ? " lei nova" : " leis novas"), () -> c.s.acervo().importar(c.sessao, p))
                .ifPresent(n -> {
                    listar();
                    javafx.application.Platform.runLater(() -> raiz.getChildren().add(1, Ui.aviso(Ui.Nivel.OK,
                            n + (n == 1 ? " lei cadastrada." : " leis cadastradas."), "A importação fica na auditoria.")));
                });
    }
}
