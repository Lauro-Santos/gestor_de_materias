package gestormaterias.apresentacao;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.rascunhos.Rascunho;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Início: avisos, números do exercício, rascunhos da própria pessoa e últimos protocolos. */
final class TelaInicio {

    private final Contexto c;
    private final Consumer<String> ir;
    private final VBox raiz = new VBox(20);

    TelaInicio(Contexto c, Consumer<String> ir) {
        this.c = c;
        this.ir = ir;
    }

    /** O que a tela mostra, lido de uma vez fora da linha da interface. */
    record Dados(int exercicio, List<Ui.Aviso> avisos, String protocoladas, String canceladas, String proximoGeral,
            String copias, String copiasDetalhe, String ocr, List<Rascunho> rascunhos, List<String> tiposDosRascunhos,
            List<Materia> ultimas, Optional<String> semDadosDaCamara) {
    }

    Node raiz() {
        raiz.setPadding(new Insets(28, 32, 28, 32));
        raiz.getChildren().setAll(Aplicativo.carregando("Carregando…"));
        Ui.emSegundoPlano(this::ler, this::mostrar, e -> raiz.getChildren().setAll(
                Ui.aviso(Ui.Nivel.ERRO, "Não foi possível carregar o início.", c.falha(e))));
        return raiz;
    }

    private static <T> Optional<T> seguro(java.util.function.Supplier<T> s) {
        try {
            return Optional.ofNullable(s.get());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    Dados ler() {
        Sessao se = c.sessao;
        var s = c.s;
        int ano = s.materias().exercicioAtual();
        List<Ui.Aviso> avisos = new ArrayList<>(c.avisosDaAbertura);
        if (se.papel().gestor()) {
            seguro(() -> s.backup().situacao(se)).ifPresent(b -> b.alertas().forEach(a ->
                    avisos.add(new Ui.Aviso(Ui.Nivel.ATENCAO, "Backup.", Ui.maiuscula(a) + "."))));
            for (CodigoDeRecuperacao.Tipo t : s.identidade().codigosDeRecuperacaoAusentes(se)) {
                avisos.add(new Ui.Aviso(Ui.Nivel.ATENCAO, "Sem código de recuperação " + t.descricao() + ".",
                        "Se as senhas se perderem, não há como voltar a entrar. Gere o código em Administração › "
                                + "Usuários e guarde-o fora do computador."));
            }
        }
        List<Materia> materias = seguro(() -> s.materias().listar(se, ano)).orElse(List.of());
        long canc = materias.stream().filter(m -> m.estado() == EstadoMateria.CANCELADA).count();
        String proximo = seguro(() -> s.numeracao().consultar(se, Escopo.geral(ano)))
                .map(q -> String.format("%03d/%d", q.proximoAutomatico(), ano)).orElse("—");
        String copias;
        String copiasDetalhe;
        Optional<java.nio.file.Path> pastaExterna = seguro(() -> s.copiaExterna().pasta(se)).flatMap(p -> p);
        if (pastaExterna.isEmpty()) {
            copias = "Não configurada";
            copiasDetalhe = "Administração › Pasta externa";
        } else {
            int problemas = seguro(() -> s.copiaExterna().comProblema(se).size()).orElse(0);
            copias = problemas == 0 ? "Em dia" : problemas + (problemas == 1 ? " pendente" : " pendentes");
            copiasDetalhe = problemas == 0 ? "todas as matérias copiadas" : "ver em Administração › Pasta externa";
        }
        String ocr = seguro(() -> s.pesquisa().situacaoDosTextos(se)).map(t -> String.valueOf(t.aguardandoOcr()))
                .orElse("—");
        List<Rascunho> rascunhos = seguro(() -> s.rascunhos().abertos(se)).orElse(List.of());
        var tipos = seguro(() -> s.tipos().listar(se, true)).orElse(List.of());
        List<String> nomesDosTipos = rascunhos.stream().map(r -> r.tipoId().flatMap(id -> tipos.stream()
                .filter(t -> t.id().equals(id)).findFirst().map(t -> t.nome())).orElse("sem tipo")).toList();
        List<Materia> ultimas = materias.stream()
                .sorted(Comparator.comparingInt((Materia m) -> m.vigente().numeroGeral()).reversed()).limit(8).toList();
        Optional<String> semDados = s.instituicao().nomeParaEntrada().isPresent() ? Optional.empty()
                : Optional.of(se.papel().gestor()
                        ? "Preencha os Dados da Câmara (Administração) antes do primeiro protocolo: o nome vai no selo."
                        : "Peça ao administrador para preencher os Dados da Câmara antes do primeiro protocolo.");
        return new Dados(ano, avisos, String.valueOf(materias.size() - canc),
                canc == 0 ? "nenhuma cancelada" : canc + (canc == 1 ? " cancelada" : " canceladas"), proximo, copias,
                copiasDetalhe, ocr, rascunhos, nomesDosTipos, ultimas, semDados);
    }

    private void mostrar(Dados d) {
        raiz.getChildren().clear();
        LocalDateTime agora = c.s.calendario().local(java.time.Instant.now());
        String dia = Ui.maiuscula(agora.getDayOfWeek().getDisplayName(TextStyle.FULL, Ui.PT_BR)) + ", "
                + agora.format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Ui.PT_BR)) + " · horário de "
                + cidade(c.s.calendario().fuso().getId());
        Button protocolar = Ui.primario("+  Protocolar matéria", () -> ir.accept("protocolar"));
        protocolar.setDisable(!c.s.identidade().pode(c.sessao, Permissao.PROTOCOLAR));
        HBox cabecalho = new HBox(new VBox(4, Ui.titulo("Início"), Ui.texto(dia, "dica")), Ui.espaco(), protocolar);
        cabecalho.setAlignment(Pos.CENTER_LEFT);
        raiz.getChildren().add(cabecalho);

        d.semDadosDaCamara().ifPresent(t -> raiz.getChildren().add(Ui.aviso(Ui.Nivel.ATENCAO,
                "Dados da Câmara não preenchidos.", t)));
        d.avisos().forEach(a -> raiz.getChildren().add(Ui.aviso(a)));

        GridPane numeros = new GridPane();
        numeros.setHgap(16);
        numeros.add(numero("Protocoladas em " + d.exercicio(), d.protocoladas(), d.canceladas()), 0, 0);
        numeros.add(numero("Próximo protocolo geral", d.proximoGeral(), "atribuído só ao confirmar"), 1, 0);
        numeros.add(numero("Cópias para a pasta externa", d.copias(), d.copiasDetalhe()), 2, 0);
        numeros.add(numero("PDFs aguardando OCR", d.ocr(), "texto para a pesquisa"), 3, 0);
        for (int i = 0; i < 4; i++) {
            var col = new javafx.scene.layout.ColumnConstraints();
            col.setPercentWidth(25);
            numeros.getColumnConstraints().add(col);
        }
        raiz.getChildren().add(numeros);

        VBox rascunhos = rascunhos(d);
        VBox ultimos = ultimos(d);
        HBox.setHgrow(ultimos, Priority.ALWAYS);
        rascunhos.setPrefWidth(360);
        rascunhos.setMinWidth(300);
        HBox baixo = new HBox(16, rascunhos, ultimos);
        baixo.setAlignment(Pos.TOP_LEFT);
        raiz.getChildren().add(baixo);
    }

    static String cidade(String fuso) {
        int i = fuso.lastIndexOf('/');
        return (i < 0 ? fuso : fuso.substring(i + 1)).replace('_', ' ');
    }

    private static Node numero(String rotulo, String valor, String detalhe) {
        Label v = new Label(valor);
        // números grandes; frases ("Não configurada") menores, para caber sem cortar
        v.getStyleClass().add(valor.matches("[0-9/—]+") ? "numero-grande" : "numero-texto");
        VBox caixa = Ui.cartao(Ui.texto(rotulo, "dica"), v, Ui.texto(detalhe, "dica"));
        caixa.setSpacing(4);
        caixa.setAccessibleText(rotulo + ": " + valor + ", " + detalhe);
        caixa.setMaxWidth(Double.MAX_VALUE);
        return caixa;
    }

    private VBox rascunhos(Dados d) {
        HBox topo = new HBox(8, Ui.texto("Meus rascunhos", "subtitulo"), Ui.texto("só você os vê", "dica"));
        topo.setAlignment(Pos.BASELINE_LEFT);
        VBox lista = new VBox(0);
        if (d.rascunhos().isEmpty()) {
            lista.getChildren().add(Ui.texto("Nenhum rascunho aberto. Ao importar um PDF, ele fica aqui até ser "
                    + "protocolado ou descartado.", "dica"));
        }
        for (int i = 0; i < d.rascunhos().size(); i++) {
            Rascunho r = d.rascunhos().get(i);
            String titulo = d.tiposDosRascunhos().get(i) + " · " + r.ementa().map(e -> "com ementa").orElse("sem ementa");
            VBox info = new VBox(2, Ui.texto(titulo, "rotulo"),
                    Ui.texto(r.nomeArquivo() + " · salvo em " + c.diaHora(r.alteradoEm()), "dica"));
            HBox.setHgrow(info, Priority.ALWAYS);
            Hyperlink continuar = new Hyperlink("Continuar");
            continuar.setAccessibleText("Continuar o rascunho " + r.nomeArquivo());
            continuar.setOnAction(e -> {
                c.rascunhoParaAbrir = r.id();
                ir.accept("protocolar");
            });
            HBox linha = new HBox(8, info, continuar);
            linha.setAlignment(Pos.CENTER_LEFT);
            linha.setStyle("-fx-padding: 10 0 10 0; -fx-border-color: transparent transparent -p-linha transparent");
            lista.getChildren().add(linha);
        }
        return Ui.cartao(topo, lista);
    }

    private VBox ultimos(Dados d) {
        Hyperlink todas = new Hyperlink("Ver todas as matérias");
        todas.setOnAction(e -> ir.accept("materias"));
        HBox topo = new HBox(Ui.texto("Últimos protocolos", "subtitulo"), Ui.espaco(), todas);
        topo.setAlignment(Pos.CENTER_LEFT);
        TableView<Materia> t = new TableView<>();
        t.setPlaceholder(new Label("Nenhuma matéria protocolada em " + d.exercicio() + "."));
        t.getColumns().add(coluna("Protocolo", 100, m -> m.vigente().protocoloGeral()));
        t.getColumns().add(coluna("Matéria", 130, m -> m.vigente().identificacao()));
        TableColumn<Materia, String> ementa = coluna("Ementa", 320, m -> m.vigente().ementa());
        ementa.setCellFactory(col -> new TableCell<>() {
            private final Label l = new Label();

            {
                l.setWrapText(true);
                l.setMaxHeight(44);
            }

            @Override
            protected void updateItem(String item, boolean vazio) {
                super.updateItem(item, vazio);
                l.setText(vazio ? null : item);
                setGraphic(vazio ? null : l);
            }
        });
        t.getColumns().add(ementa);
        t.getColumns().add(coluna("Data", 110, m -> c.diaHora(m.vigente().dataOficial())));
        TableColumn<Materia, Materia> situacao = new TableColumn<>("Situação");
        situacao.setPrefWidth(130);
        situacao.setCellValueFactory(v -> new javafx.beans.property.ReadOnlyObjectWrapper<>(v.getValue()));
        situacao.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Materia m, boolean vazio) {
                super.updateItem(m, vazio);
                if (vazio || m == null) {
                    setGraphic(null);
                    return;
                }
                VersaoDaMateria v = m.vigente();
                boolean cancelada = m.estado() == EstadoMateria.CANCELADA;
                Label p = Ui.pilula(cancelada ? "Cancelada" : "Protocolada", cancelada ? "erro" : "ok");
                VBox caixa = new VBox(2, p);
                if (v.versao() > 1) {
                    caixa.getChildren().add(Ui.texto("v" + v.versao(), "dica"));
                }
                setGraphic(caixa);
            }
        });
        t.getColumns().add(situacao);
        t.getItems().setAll(d.ultimas());
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setFixedCellSize(56);
        t.setPrefHeight(42 + 56 * Math.max(3, d.ultimas().size()) + 4);
        return Ui.cartao(topo, t);
    }

    private static TableColumn<Materia, String> coluna(String nome, double largura,
            java.util.function.Function<Materia, String> valor) {
        TableColumn<Materia, String> col = new TableColumn<>(nome);
        col.setPrefWidth(largura);
        col.setCellValueFactory(v -> new ReadOnlyStringWrapper(valor.apply(v.getValue())));
        col.setSortable(false);
        return col;
    }
}
