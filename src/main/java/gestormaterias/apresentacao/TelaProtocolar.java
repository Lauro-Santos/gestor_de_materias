package gestormaterias.apresentacao;

import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.materias.AutoresDeOutroExercicio;
import gestormaterias.aplicacao.numeracao.ExercicioAConfirmar;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar;
import gestormaterias.aplicacao.documentos.SobreposicaoAConfirmar;
import gestormaterias.aplicacao.documentos.SobreposicaoDoSelo;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.extracao.ExtracaoAssistida;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.FormaDeEntrega;
import gestormaterias.dominio.semelhanca.LeiSemelhante;
import gestormaterias.dominio.semelhanca.Semelhanca;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

/**
 * Protocolar matéria em 4 passos (protótipo): 1 arquivo, 2 dados, 3 selo, 4 conferir e
 * protocolar. Tudo fica no rascunho até o protocolo: nenhum número é consumido antes (§3, §8).
 */
final class TelaProtocolar {

    private static final List<String> PASSOS = List.of("Arquivo", "Dados", "Selo", "Conferir e protocolar");

    private final Contexto c;
    private final Consumer<String> ir;
    private final VBox raiz = new VBox(20);
    private final int exercicio;

    private Rascunho rascunho;
    private Documento documento;
    private List<TipoDeMateria> tipos = List.of();
    private List<Autor> autores = List.of();
    private int passo;

    // passo 2: valores em edição
    private final ComboBox<TipoDeMateria> campoTipo = new ComboBox<>();
    private final TextArea campoEmenta = new TextArea();
    private final List<String> autoresEscolhidos = new ArrayList<>();
    private EditorDoSelo editor;

    TelaProtocolar(Contexto c, Consumer<String> ir) {
        this.c = c;
        this.ir = ir;
        this.exercicio = c.s.materias().exercicioAtual();
    }

    Node raiz() {
        raiz.setPadding(new Insets(28, 32, 28, 32));
        raiz.setMaxWidth(1180);
        if (!c.s.identidade().pode(c.sessao, Permissao.PROTOCOLAR)) {
            raiz.getChildren().setAll(Ui.titulo("Protocolar matéria"), Ui.aviso(Ui.Nivel.INFO,
                    "Sem permissão.", "Sua conta não tem permissão para protocolar. Fale com o administrador."));
            return raiz;
        }
        String abrir = c.rascunhoParaAbrir;
        c.rascunhoParaAbrir = null;
        if (abrir != null) {
            carregando();
            Ui.emSegundoPlano(() -> c.s.rascunhos().buscar(c.sessao, abrir).orElseThrow(), this::abrir,
                    e -> inicio(Ui.aviso(Ui.Nivel.ERRO, "O rascunho não pôde ser aberto.", c.falha(e))));
        } else {
            inicio(null);
        }
        return raiz;
    }

    private void carregando() {
        raiz.getChildren().setAll(Aplicativo.carregando("Carregando…"));
    }

    // ------------------------------------------------------------------ começo: importar ou continuar

    private void inicio(Node aviso) {
        rascunho = null;
        raiz.getChildren().setAll(new VBox(4, Ui.titulo("Protocolar matéria"),
                Ui.texto("Importe o PDF da matéria. O número só é atribuído no último passo, ao protocolar.", "texto2")));
        if (aviso != null) {
            raiz.getChildren().add(aviso);
        }
        Button escolher = Ui.primario("Escolher o PDF…", this::escolherArquivo);
        VBox soltar = new VBox(10, Icones.icone("arquivo", 32, javafx.scene.paint.Color.web("#5B7FA8")),
                Ui.texto("Arraste o PDF para cá", "subtitulo"), Ui.texto("ou", "dica"), escolher,
                Ui.texto("O arquivo de origem não é alterado: o Protocola guarda uma cópia.", "dica"));
        soltar.setAlignment(Pos.CENTER);
        soltar.getStyleClass().add("cartao");
        soltar.setStyle("-fx-border-style: segments(8, 5); -fx-border-width: 2; -fx-padding: 36;");
        soltar.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles() && pdf(e.getDragboard().getFiles()).isPresent()) {
                e.acceptTransferModes(TransferMode.COPY);
            }
            e.consume();
        });
        soltar.setOnDragDropped(e -> {
            Optional<File> f = pdf(e.getDragboard().getFiles());
            f.ifPresent(arquivo -> importar(arquivo.toPath()));
            e.setDropCompleted(f.isPresent());
            e.consume();
        });
        raiz.getChildren().add(soltar);

        VBox lista = new VBox(0);
        Label titulo = Ui.texto("Meus rascunhos", "subtitulo");
        VBox cartao = Ui.cartao(new HBox(8, titulo, Ui.texto("só você os vê; não consomem número", "dica")), lista);
        raiz.getChildren().add(cartao);
        Ui.emSegundoPlano(() -> c.s.rascunhos().abertos(c.sessao), abertos -> {
            if (abertos.isEmpty()) {
                lista.getChildren().add(Ui.texto("Nenhum rascunho aberto.", "dica"));
            }
            for (Rascunho r : abertos) {
                VBox info = new VBox(2, Ui.texto(r.nomeArquivo(), "rotulo"), Ui.texto(r.ementa().map(e -> resumir(e, 90))
                        .orElse("sem ementa") + " · salvo em " + c.diaHora(r.alteradoEm()), "dica"));
                HBox.setHgrow(info, Priority.ALWAYS);
                Button continuar = Ui.botao("Continuar", () -> abrir(r), "leve");
                continuar.setAccessibleText("Continuar o rascunho " + r.nomeArquivo());
                HBox linha = new HBox(8, info, continuar);
                linha.setAlignment(Pos.CENTER_LEFT);
                linha.setStyle("-fx-padding: 10 0 10 0; -fx-border-color: transparent transparent -p-linha transparent");
                lista.getChildren().add(linha);
            }
        }, e -> lista.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    private static Optional<File> pdf(List<File> arquivos) {
        return arquivos.stream().filter(f -> f.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")).findFirst();
    }

    private void escolherArquivo() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Escolher o PDF da matéria");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf", "*.PDF"));
        File f = fc.showOpenDialog(c.palco);
        if (f != null) {
            importar(f.toPath());
        }
    }

    /** Importa o PDF e abre o rascunho no passo 1. */
    void importar(Path arquivo) {
        carregando();
        Ui.emSegundoPlano(() -> c.s.rascunhos().importar(c.sessao, arquivo), imp -> {
            abrir(imp.rascunho());
            if (imp.retomado()) {
                raiz.getChildren().add(2, Ui.aviso(Ui.Nivel.INFO, "Rascunho retomado.",
                        "Este PDF já tinha um rascunho aberto; ele foi retomado, sem criar outro."));
            }
        }, e -> inicio(Ui.aviso(Ui.Nivel.ERRO, "O PDF não foi importado.", c.falha(e))));
    }

    // ------------------------------------------------------------------ rascunho aberto

    private record Abertura(Rascunho rascunho, Documento documento, List<TipoDeMateria> tipos, List<Autor> autores) {
    }

    private void abrir(Rascunho r) {
        carregando();
        Ui.emSegundoPlano(() -> new Abertura(r, c.s.rascunhos().documento(c.sessao, r.documentoHash()).orElseThrow(),
                c.s.tipos().listar(c.sessao, false), c.s.autores().listar(c.sessao, exercicio, false)), a -> {
                    rascunho = a.rascunho();
                    documento = a.documento();
                    tipos = a.tipos();
                    autores = a.autores();
                    carregarCampos();
                    mostrar(1);
                }, e -> inicio(Ui.aviso(Ui.Nivel.ERRO, "O rascunho não pôde ser aberto.", c.falha(e))));
    }

    private void carregarCampos() {
        campoTipo.getItems().setAll(tipos);
        campoTipo.setValue(rascunho.tipoId().flatMap(id -> tipos.stream().filter(t -> t.id().equals(id)).findFirst())
                .orElse(null));
        campoEmenta.setText(rascunho.ementa().orElse(""));
        autoresEscolhidos.clear();
        autoresEscolhidos.addAll(rascunho.autorIds());
    }

    private boolean comSelo() {
        return RecepcaoDePdf.formaPrevista(documento) == FormaDeEntrega.SELO;
    }

    private void mostrar(int novo) {
        passo = novo;
        HBox cabecalho = new HBox(new VBox(4, Ui.titulo("Protocolar matéria"), Ui.texto(rascunho.nomeArquivo()
                + " · rascunho salvo em " + c.diaHora(rascunho.alteradoEm()), "dica")), Ui.espaco(),
                Ui.botao("Fechar o rascunho", () -> inicio(null), "leve"));
        cabecalho.setAlignment(Pos.CENTER_LEFT);
        Node corpo = switch (novo) {
            case 1 -> passoArquivo();
            case 2 -> passoDados();
            case 3 -> passoSelo();
            default -> passoConferir();
        };
        raiz.getChildren().setAll(cabecalho, etapas(), corpo, rodape());
    }

    /** Indicador dos passos; cada um é um botão para ir direto a ele. */
    private Node etapas() {
        HBox h = new HBox(8);
        h.setAccessibleText("Passo " + passo + " de 4: " + PASSOS.get(passo - 1));
        for (int i = 1; i <= 4; i++) {
            int n = i;
            Button b = new Button(n + "  " + PASSOS.get(n - 1));
            b.setMnemonicParsing(false);
            b.getStyleClass().addAll("leve", "etapa");
            if (n == passo) {
                b.getStyleClass().add("etapa-atual");
                b.setAccessibleText("Passo atual: " + PASSOS.get(n - 1));
            }
            b.setOnAction(e -> irParaPasso(n));
            h.getChildren().add(b);
            if (n < 4) {
                Label seta = new Label("›");
                seta.getStyleClass().add("dica");
                h.getChildren().add(seta);
            }
        }
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private Node rodape() {
        Button descartar = Ui.botao("Descartar o rascunho", this::descartar, "leve", "perigo-texto");
        HBox h = new HBox(12, descartar, Ui.espaco());
        if (passo > 1) {
            h.getChildren().add(Ui.botao("Voltar", () -> irParaPasso(passo - 1), "leve"));
        }
        if (passo < 4) {
            Button proximo = Ui.primario("Próximo: " + PASSOS.get(passo), () -> irParaPasso(passo + 1));
            proximo.setDefaultButton(passo != 2);
            h.getChildren().add(proximo);
        }
        h.setAlignment(Pos.CENTER_LEFT);
        h.setStyle("-fx-padding: 16 0 0 0; -fx-border-color: -p-linha transparent transparent transparent");
        return h;
    }

    /** Sai do passo atual gravando o que foi preenchido. */
    private void irParaPasso(int n) {
        if (passo == 2) {
            salvarDados(() -> mostrar(n));
        } else {
            mostrar(n);
        }
    }

    private void salvarDados(Runnable depois) {
        String tipoId = campoTipo.getValue() == null ? null : campoTipo.getValue().id();
        String ementa = campoEmenta.getText().isBlank() ? null : campoEmenta.getText().strip();
        List<String> ids = List.copyOf(autoresEscolhidos);
        Ui.emSegundoPlano(() -> c.s.rascunhos().salvar(c.sessao, rascunho.id(), tipoId, ementa, ids), r -> {
            rascunho = r;
            depois.run();
        }, e -> raiz.getChildren().add(raiz.getChildren().size() - 1,
                Ui.aviso(Ui.Nivel.ERRO, "Os dados não foram salvos.", c.falha(e))));
    }

    private void descartar() {
        if (!confirmar("Descartar o rascunho?", Ui.texto("O rascunho de " + rascunho.nomeArquivo() + " será "
                + "descartado. Nenhum número é consumido e o PDF continua guardado.", "texto2"), "Descartar")) {
            return;
        }
        Ui.emSegundoPlano(() -> c.s.rascunhos().descartar(c.sessao, rascunho.id()),
                r -> inicio(Ui.aviso(Ui.Nivel.OK, "Rascunho descartado.", r.nomeArquivo())),
                e -> raiz.getChildren().add(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    // ------------------------------------------------------------------ passo 1: arquivo

    private Node passoArquivo() {
        GridPane g = grade();
        linha(g, 0, "Arquivo", rascunho.nomeArquivo());
        linha(g, 1, "PDF", documento.resumo());
        linha(g, 2, "Impressão digital (SHA-256)", Documento.abreviar(documento.hash()) + "…");
        linha(g, 3, "Entrega", entrega());
        VBox v = new VBox(16, Ui.cartao(Ui.texto("O PDF importado", "subtitulo"), g,
                Ui.botao("Abrir o PDF", () -> abrirPdf(documento.hash()), "leve")));
        if (documento.assinado()) {
            v.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "PDF assinado digitalmente.", "O original fica guardado "
                    + "intacto. O selo só é aplicado se a validação confirmar que as assinaturas continuam íntegras e "
                    + "o permitem; senão, sai um comprovante separado. A confiança no certificado não é verificada aqui."));
        }
        return v;
    }

    private String entrega() {
        return RecepcaoDePdf.impedimento(documento)
                .map(m -> FormaDeEntrega.COMPROVANTE.descricao() + " (" + m + ")")
                .orElse(RecepcaoDePdf.dependeDaValidacao(documento)
                        ? "PDF com selo, se a validação das assinaturas permitir; senão, comprovante separado"
                        : FormaDeEntrega.SELO.descricao());
    }

    private void abrirPdf(String hash) {
        Ui.emSegundoPlano(() -> c.s.rascunhos().caminhoDoPdf(c.sessao, hash), c::abrir,
                e -> raiz.getChildren().add(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    // ------------------------------------------------------------------ passo 2: dados

    private Node passoDados() {
        VBox v = new VBox(16);
        if (tipos.isEmpty() || autores.isEmpty()) {
            v.getChildren().add(Ui.aviso(Ui.Nivel.ATENCAO, "Falta cadastro.", (tipos.isEmpty()
                    ? "Não há tipo de matéria ativo. " : "") + (autores.isEmpty() ? "Não há autor ativo em " + exercicio
                    + ". " : "") + "Cadastre em Tipos e autores."));
        }
        campoTipo.setConverter(new StringConverter<>() {
            @Override
            public String toString(TipoDeMateria t) {
                return t == null ? "" : t.nome() + t.sigla().map(s -> " (" + s + ")").orElse("");
            }

            @Override
            public TipoDeMateria fromString(String s) {
                return null;
            }
        });
        campoTipo.setPromptText("Escolha o tipo");
        campoTipo.setMaxWidth(420);
        campoEmenta.setWrapText(true);
        campoEmenta.setPrefRowCount(4);
        campoEmenta.setPromptText("Resumo do assunto da matéria, como vai no selo e nos relatórios");

        VBox autoresBox = new VBox(6);
        ComboBox<Autor> adicionar = new ComboBox<>();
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
        Runnable[] redesenhar = new Runnable[1];
        redesenhar[0] = () -> {
            autoresBox.getChildren().clear();
            if (autoresEscolhidos.isEmpty()) {
                autoresBox.getChildren().add(Ui.texto("Nenhum autor escolhido.", "dica"));
            }
            for (int i = 0; i < autoresEscolhidos.size(); i++) {
                int pos = i;
                String id = autoresEscolhidos.get(i);
                String nome = nomeDoAutor(id);
                Label l = new Label((i + 1) + ". " + nome + (i == 0 ? "  (principal)" : ""));
                HBox.setHgrow(l, Priority.ALWAYS);
                l.setMaxWidth(Double.MAX_VALUE);
                Button subir = Ui.botao("↑", () -> {
                    autoresEscolhidos.add(pos - 1, autoresEscolhidos.remove(pos));
                    redesenhar[0].run();
                }, "leve");
                subir.setAccessibleText("Subir " + nome);
                subir.setDisable(i == 0);
                Button tirar = Ui.botao("Remover", () -> {
                    autoresEscolhidos.remove(pos);
                    redesenhar[0].run();
                }, "leve");
                tirar.setAccessibleText("Remover " + nome);
                HBox linha = new HBox(8, l, subir, tirar);
                linha.setAlignment(Pos.CENTER_LEFT);
                autoresBox.getChildren().add(linha);
            }
            adicionar.getItems().setAll(autores.stream().filter(a -> !autoresEscolhidos.contains(a.id())).toList());
        };
        adicionar.setOnAction(e -> {
            Autor a = adicionar.getValue();
            if (a != null) {
                autoresEscolhidos.add(a.id());
                javafx.application.Platform.runLater(() -> {
                    adicionar.setValue(null);
                    redesenhar[0].run();
                });
            }
        });
        redesenhar[0].run();

        VBox sugestao = new VBox(10);
        Button sugerir = Ui.botao("Sugerir a partir do texto do PDF", () -> sugerir(sugestao, redesenhar[0]), "leve");
        VBox form = Ui.cartao(Ui.campo("Tipo de matéria", campoTipo, null),
                Ui.campo("Ementa", campoEmenta, null),
                Ui.campo("Autores", new VBox(8, autoresBox, adicionar), "O primeiro é o autor principal."));
        form.setSpacing(16);
        v.getChildren().addAll(new HBox(12, sugerir, Ui.texto("Nada é gravado sem a sua confirmação.", "dica")),
                sugestao, form);
        ((HBox) v.getChildren().get(v.getChildren().size() - 3)).setAlignment(Pos.CENTER_LEFT);
        return v;
    }

    private String nomeDoAutor(String id) {
        return autores.stream().filter(a -> a.id().equals(id)).findFirst().map(Autor::nome)
                .orElse("(autor de outro exercício)");
    }

    /** Extração assistida (§3): mostra cada sugestão com onde foi achada; a pessoa escolhe o que usar. */
    private void sugerir(VBox alvo, Runnable redesenharAutores) {
        alvo.getChildren().setAll(Aplicativo.carregando("Lendo o texto do PDF…"));
        Ui.emSegundoPlano(() -> c.s.rascunhos().sugerir(c.sessao, rascunho.id()),
                x -> mostrarSugestao(alvo, x, redesenharAutores),
                e -> alvo.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    private void mostrarSugestao(VBox alvo, ServicoDeRascunhos.Extracao x, Runnable redesenharAutores) {
        ExtracaoAssistida.Sugestao sg = x.sugestao();
        VBox v = new VBox(12, new HBox(8, Ui.texto("Sugestões do PDF", "subtitulo"),
                Ui.texto("texto: " + x.texto().descricao(), "dica")));
        if (x.ocrDisponivel()) {
            v.getChildren().add(new HBox(10, Ui.texto("O PDF tem páginas digitalizadas ainda sem texto.", "texto2"),
                    Ui.botao("Fazer o OCR (alguns segundos por página)", () -> {
                        alvo.getChildren().setAll(Aplicativo.carregando("Fazendo o OCR…"));
                        Ui.emSegundoPlano(() -> {
                            c.s.rascunhos().fazerOcr(c.sessao, rascunho.id());
                            return c.s.rascunhos().sugerir(c.sessao, rascunho.id());
                        }, y -> mostrarSugestao(alvo, y, redesenharAutores),
                                e -> alvo.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
                    }, "leve")));
        }
        sg.tipo().ifPresent(t -> v.getChildren().add(sugestaoLinha("Tipo: " + t.nome(), "achado em: " + t.trecho(),
                () -> tipos.stream().filter(tp -> tp.id().equals(t.id())).findFirst().ifPresent(campoTipo::setValue))));
        sg.ementa().ifPresent(e -> v.getChildren().add(sugestaoLinha("Ementa: " + e, null,
                () -> campoEmenta.setText(e))));
        if (!sg.autores().isEmpty()) {
            v.getChildren().add(sugestaoLinha("Autores: " + sg.autores().stream().map(ExtracaoAssistida.Achado::nome)
                    .collect(Collectors.joining("; ")), "achados em: " + sg.autores().stream()
                    .map(ExtracaoAssistida.Achado::trecho).collect(Collectors.joining(" · ")), () -> {
                        autoresEscolhidos.clear();
                        sg.autores().forEach(a -> autoresEscolhidos.add(a.id()));
                        redesenharAutores.run();
                    }));
        }
        if (!sg.nomesNaoCadastrados().isEmpty()) {
            v.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "Nomes não cadastrados.", "O texto cita "
                    + String.join("; ", sg.nomesNaoCadastrados()) + ", que não estão entre os autores de " + exercicio
                    + ". Se forem autores, cadastre-os."));
        }
        sg.numeroNoPdf().ifPresent(n -> v.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "Número no PDF.",
                "O PDF traz o número " + n + ". Ele não é usado: o número é atribuído no protocolo.")));
        if (!sg.ausentes().isEmpty()) {
            v.getChildren().add(Ui.texto("Não encontrado no texto: " + sg.ausentes().stream().sorted()
                    .map(ExtracaoAssistida.Campo::descricao).collect(Collectors.joining(", ")) + ".", "dica"));
        }
        alvo.getChildren().setAll(Ui.cartao(v));
    }

    private static Node sugestaoLinha(String texto, String onde, Runnable usar) {
        VBox info = new VBox(2, Ui.texto(texto, "rotulo"));
        if (onde != null) {
            info.getChildren().add(Ui.texto(onde, "dica"));
        }
        HBox.setHgrow(info, Priority.ALWAYS);
        Button b = Ui.botao("Usar", usar, "leve");
        b.setAccessibleText("Usar a sugestão: " + texto);
        b.setOnAction(e -> {
            usar.run();
            b.setText("Usado ✓");
            b.setDisable(true);
        });
        HBox h = new HBox(10, info, b);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    // ------------------------------------------------------------------ passo 3: selo

    private Node passoSelo() {
        VBox v = new VBox(16);
        Button previa = Ui.botao(comSelo() ? "Ver a prévia do PDF com selo" : "Ver a prévia do comprovante",
                this::previa, "leve");
        if (!comSelo()) {
            v.getChildren().addAll(Ui.aviso(Ui.Nivel.INFO, "Este PDF recebe comprovante separado.",
                    RecepcaoDePdf.impedimento(documento).map(Ui::maiuscula).orElse("") + ". O PDF original fica "
                            + "intacto e o comprovante sai num PDF à parte, com os mesmos dados do selo."), previa);
            return v;
        }
        if (RecepcaoDePdf.dependeDaValidacao(documento)) {
            v.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "PDF assinado.", "O selo só é aplicado se a validação das "
                    + "assinaturas permitir; senão, sai um comprovante separado. A prévia mostra o que vai acontecer."));
        }
        previa.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        editor = new EditorDoSelo(c, rascunho.selo(), documento.paginas(),
                p -> c.s.rascunhos().desenharPagina(c.sessao, rascunho.id(), p, 110f), this::gravarSelo);
        Label instrucao = Ui.texto("Arraste o selo para uma área sem texto, ou com o mínimo de "
                + "informação. Com o selo selecionado, as setas o movem.", "texto2");
        HBox.setHgrow(instrucao, Priority.ALWAYS);
        HBox topo = new HBox(12, instrucao, previa);
        topo.setAlignment(Pos.CENTER_LEFT);
        v.getChildren().addAll(topo, Ui.cartao(editor.raiz()));
        return v;
    }

    private int gravacoes;

    private void gravarSelo(ConfiguracaoDoSelo cfg) {
        int esta = ++gravacoes;
        Ui.emSegundoPlano(() -> c.s.rascunhos().definirSelo(c.sessao, rascunho.id(), cfg), r -> {
            if (esta == gravacoes) {
                rascunho = r;
            }
        }, e -> editor.mostrarErro(c.falha(e)));
    }

    private void previa() {
        Ui.emSegundoPlano(() -> c.s.rascunhos().previa(c.sessao, rascunho.id()), p -> {
            c.abrir(p.arquivo());
            if (p.sobreposicao() != null) {
                raiz.getChildren().add(raiz.getChildren().size() - 1, Ui.aviso(Ui.Nivel.ATENCAO,
                        "Possível conteúdo coberto pelo selo.", p.sobreposicao().resumo()
                                + ". Confira a prévia e ajuste a posição dessas páginas."));
            }
            if (p.motivo() != null) {
                raiz.getChildren().add(raiz.getChildren().size() - 1, Ui.aviso(Ui.Nivel.ATENCAO,
                        "Selo não aplicado na prévia.", Ui.maiuscula(p.motivo()) + ". Sai um comprovante separado."));
            }
        }, e -> raiz.getChildren().add(raiz.getChildren().size() - 1,
                Ui.aviso(Ui.Nivel.ERRO, "A prévia não foi gerada.", c.falha(e))));
    }

    // ------------------------------------------------------------------ passo 4: conferir e protocolar

    private Node passoConferir() {
        VBox v = new VBox(16);
        List<String> faltas = new ArrayList<>();
        if (rascunho.tipoId().isEmpty()) {
            faltas.add("tipo");
        }
        if (rascunho.ementa().isEmpty()) {
            faltas.add("ementa");
        }
        if (rascunho.autorIds().isEmpty()) {
            faltas.add("autores");
        }
        GridPane g = grade();
        linha(g, 0, "Tipo", rascunho.tipoId().map(id -> tipos.stream().filter(t -> t.id().equals(id)).findFirst()
                .map(TipoDeMateria::nome).orElse("(tipo inativo)")).orElse("— falta preencher"));
        linha(g, 1, "Ementa", rascunho.ementa().orElse("— falta preencher"));
        linha(g, 2, "Autores", rascunho.autorIds().isEmpty() ? "— falta preencher"
                : rascunho.autorIds().stream().map(this::nomeDoAutor).collect(Collectors.joining("; ")));
        linha(g, 3, "Arquivo", rascunho.nomeArquivo() + " (" + documento.resumo() + ")");
        linha(g, 4, "Entrega", entrega());
        if (comSelo()) {
            linha(g, 5, "Selo", rascunho.selo().descricao());
        }
        Label proximo = Ui.texto("", "texto2");
        Ui.emSegundoPlano(() -> c.s.numeracao().consultar(c.sessao, Escopo.geral(exercicio)).proximoAutomatico(),
                n -> proximo.setText(String.format("Se ninguém protocolar antes, o protocolo geral será %03d/%d. "
                        + "O número só é atribuído ao confirmar.", n, exercicio)), e -> proximo.setText(""));
        v.getChildren().add(Ui.cartao(Ui.texto("Confira antes de protocolar", "subtitulo"), g, proximo));

        VBox semelhantes = new VBox(8);
        v.getChildren().add(semelhantes);
        rascunho.ementa().ifPresent(ementa -> {
            semelhantes.getChildren().setAll(Ui.texto("Procurando ementas semelhantes…", "dica"));
            String tipoId = rascunho.tipoId().orElse(null);
            Ui.emSegundoPlano(() -> c.s.semelhanca().analisar(c.sessao, ementa, null, tipoId),
                    a -> semelhantes.getChildren().setAll(analise(a)),
                    e -> semelhantes.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
        });

        Button protocolar = Ui.primario("Protocolar", () -> protocolar(Set.of()));
        protocolar.setId("protocolar");
        protocolar.setDefaultButton(true);
        if (!faltas.isEmpty()) {
            protocolar.setDisable(true);
            v.getChildren().add(Ui.aviso(Ui.Nivel.ATENCAO, "Falta preencher.", "Volte ao passo Dados e preencha: "
                    + String.join(", ", faltas) + "."));
        }
        HBox acao = new HBox(12, protocolar, Ui.texto("Atribui os números e grava o selo. Depois disso, mudanças só "
                + "por correção, com motivo.", "dica"));
        acao.setAlignment(Pos.CENTER_LEFT);
        v.getChildren().add(acao);
        return v;
    }

    private Node analise(ServicoDeSemelhanca.Analise a) {
        if (a.semelhancas().isEmpty() && a.leis().isEmpty()) {
            return Ui.aviso(Ui.Nivel.OK, "Nenhuma ementa semelhante.", "Comparada com " + a.comparadas()
                    + " matéria(s) de " + exercicio + (a.comparouLeis() ? " e " + a.leisComparadas()
                    + " lei(s) do acervo" : "") + ".");
        }
        VBox v = new VBox(8, Ui.aviso(Ui.Nivel.ATENCAO, "Há ementas semelhantes.", "Confira antes de protocolar. "
                + "A nota vai de 0 a 100 e não é probabilidade; a decisão é sua."));
        v.getChildren().add(Ui.cartao(listaDeSemelhancas(a.semelhancas(), a.leis())));
        return v;
    }

    private static Node listaDeSemelhancas(List<Semelhanca> materias, List<LeiSemelhante> leis) {
        VBox v = new VBox(10);
        for (Semelhanca x : materias) {
            v.getChildren().add(new VBox(2, Ui.texto(x.nota() + " · " + x.identificacao() + " (protocolo geral "
                    + x.protocoloGeral() + ", " + x.tipo() + ")", "rotulo"), Ui.texto(x.ementa(), "texto2"),
                    Ui.texto(x.emComum().isEmpty() ? "" : "em comum: " + String.join(", ", x.emComum()), "dica")));
        }
        if (!leis.isEmpty()) {
            v.getChildren().add(Ui.texto("Leis do acervo (não são matérias protocoladas)", "subtitulo"));
        }
        for (LeiSemelhante x : leis) {
            v.getChildren().add(new VBox(2, Ui.texto(x.nota() + " · " + x.identificacao() + " — " + x.situacao()
                    + " (" + x.jurisdicao() + "; fonte: " + x.fonte() + ")", "rotulo"), Ui.texto(x.ementa(), "texto2")));
        }
        return v;
    }

    /** Protocola; as confirmações que o serviço pede viram diálogos, e então tenta de novo. */
    private void protocolar(Set<String> conferidas) {
        protocolar(conferidas, null);
    }

    private void protocolar(Set<String> conferidas, SobreposicaoDoSelo sobreposicao) {
        Button b = (Button) raiz.lookup("#protocolar");
        if (b != null) {
            b.setDisable(true);
            b.setText("Protocolando…");
        }
        Ui.emSegundoPlano(() -> c.s.materias().protocolar(c.sessao, rascunho.id(), conferidas, sobreposicao), this::protocolada, e -> {
            if (b != null) {
                b.setDisable(false);
                b.setText("Protocolar");
            }
            if (e instanceof SemelhancasAConfirmar sc) {
                ScrollPane lista = new ScrollPane(listaDeSemelhancas(sc.semelhancas(), sc.leis()));
                lista.setFitToWidth(true);
                lista.setPrefViewportHeight(300);
                if (confirmar("Ementas semelhantes", new VBox(10, Ui.texto(Ui.maiuscula(sc.getMessage()) + ".",
                        "texto2"), lista), "Conferi, protocolar mesmo assim")) {
                    Set<String> ids = new HashSet<>(conferidas);
                    sc.semelhancas().forEach(x -> ids.add(x.materiaId()));
                    sc.leis().forEach(x -> ids.add(x.leiId()));
                    protocolar(ids, sobreposicao);
                } else {
                    naoFeito(null);
                }
            } else if (e instanceof SobreposicaoAConfirmar alerta) {
                if (confirmar("Possível sobreposição do selo",
                        Ui.texto(Ui.maiuscula(alerta.getMessage()) + ". O fundo branco pode esconder texto ou imagens. "
                                + "Volte para reposicionar o selo, ou confirme apenas após conferir o documento.", "texto2"),
                        "Conferi, protocolar mesmo assim")) {
                    protocolar(conferidas, alerta.sobreposicao());
                } else {
                    naoFeito("Volte ao passo Selo para ajustar as páginas indicadas.");
                }
            } else if (e instanceof ExercicioAConfirmar ex) {
                if (confirmar("Primeiro protocolo de " + ex.exercicio(), Ui.texto("Data e hora deste computador: "
                        + c.dataHora(ex.agora()) + ". Confira no relógio: se estiverem erradas, o número e a data "
                        + "oficial sairão errados.", "texto2"), "Estão certas, protocolar")) {
                    Ui.emSegundoPlano(() -> {
                        c.s.materias().confirmarExercicio(c.sessao, ex.exercicio());
                        return Boolean.TRUE;
                    }, ok -> protocolar(conferidas, sobreposicao), f -> naoFeito(c.falha(f)));
                } else {
                    naoFeito("Acerte a data e a hora do computador e tente de novo.");
                }
            } else if (e instanceof AutoresDeOutroExercicio ae) {
                trocarAutores(ae, conferidas);
            } else {
                naoFeito(c.falha(e));
            }
        });
    }

    private void trocarAutores(AutoresDeOutroExercicio e, Set<String> conferidas) {
        String trocas = e.trocas().stream().map(t -> t.exercicioDoAutor() == e.exercicio()
                ? t.nome() + " (já é de " + e.exercicio() + ")"
                : t.nome() + " (" + t.exercicioDoAutor() + ") → " + t.sugeridoNome().map(n -> n + " (" + e.exercicio()
                        + ")").orElse("não há autor com esse nome em " + e.exercicio()))
                .collect(Collectors.joining("\n"));
        Optional<List<String>> ids = e.autoresSugeridos();
        if (ids.isEmpty()) {
            naoFeito("Os autores são cadastrados por ano e este protocolo é de " + e.exercicio() + ":\n" + trocas
                    + "\nCadastre ou copie os autores para " + e.exercicio() + " e escolha-os no passo Dados.");
            return;
        }
        if (!confirmar("Autores de outro ano", Ui.texto("Os autores são cadastrados por ano e este protocolo é de "
                + e.exercicio() + ". Trocar pelos autores de " + e.exercicio() + "?\n\n" + trocas, "texto2"),
                "Trocar e protocolar")) {
            naoFeito(null);
            return;
        }
        Ui.emSegundoPlano(() -> c.s.rascunhos().salvar(c.sessao, rascunho.id(), rascunho.tipoId().orElse(null),
                rascunho.ementa().orElse(null), ids.get()), r -> {
                    rascunho = r;
                    autoresEscolhidos.clear();
                    autoresEscolhidos.addAll(r.autorIds());
                    protocolar(conferidas);
                }, f -> naoFeito(c.falha(f)));
    }

    private void naoFeito(String motivo) {
        raiz.getChildren().add(raiz.getChildren().size() - 1, Ui.aviso(motivo == null ? Ui.Nivel.INFO : Ui.Nivel.ERRO,
                "Protocolo não feito.", (motivo == null ? "" : motivo + " ")
                        + "Nenhum número foi consumido e o rascunho continua aberto."));
    }

    private void protocolada(Materia m) {
        VersaoDaMateria v = m.vigente();
        boolean selo = v.formaDeEntrega() == FormaDeEntrega.SELO;
        Label numero = new Label(v.identificacao());
        numero.getStyleClass().add("numero-grande");
        GridPane g = grade();
        linha(g, 0, "Protocolo geral", v.protocoloGeral());
        linha(g, 1, "Data oficial", c.dataHora(v.dataOficial()));
        linha(g, 2, "Entrega", v.formaDeEntrega().descricao());
        Label copia = Ui.texto("", "dica");
        Ui.emSegundoPlano(() -> c.s.copiaExterna().consultar(c.sessao, m.id()), cp -> copia.setText("Cópia para a "
                + "pasta externa: " + cp.situacao().map(sc -> sc.estado().descricao()
                        + sc.detalheOpcional().map(d -> " — " + d).orElse("")).orElse("ainda não processada")),
                e -> copia.setText(""));
        HBox acoes = new HBox(12, Ui.primario(selo ? "Abrir o PDF com selo" : "Abrir o comprovante",
                () -> abrirPdf(v.documentoProtocolado())),
                Ui.botao("Protocolar outra matéria", () -> inicio(null), "leve"),
                Ui.botao("Ir para o Início", () -> ir.accept("inicio"), "leve"));
        raiz.getChildren().setAll(Ui.titulo("Protocolar matéria"),
                Ui.aviso(Ui.Nivel.OK, "Matéria protocolada.", v.identificacao() + ", protocolo geral "
                        + v.protocoloGeral() + "."),
                Ui.cartao(numero, Ui.texto(v.tipoNome() + " · " + resumir(v.ementa(), 160), "texto2"), g, copia, acoes));
        rascunho = null;
    }

    // ------------------------------------------------------------------ apoio

    private static GridPane grade() {
        GridPane g = new GridPane();
        g.setHgap(20);
        g.setVgap(10);
        return g;
    }

    private static void linha(GridPane g, int i, String rotulo, String valor) {
        Label r = Ui.texto(rotulo, "dica");
        r.setMinWidth(170);
        Label v = Ui.texto(valor, "texto2");
        v.setMaxWidth(720);
        g.add(r, 0, i);
        g.add(v, 1, i);
    }

    private static String resumir(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private boolean confirmar(String titulo, Node corpo, String sim) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(c.palco);
        d.setTitle(titulo);
        d.setHeaderText(null);
        VBox v = new VBox(12, Ui.texto(titulo, "subtitulo"), corpo);
        v.setPrefWidth(560);
        d.getDialogPane().setContent(v);
        d.getDialogPane().getStylesheets().setAll(c.cena.getStylesheets());
        ButtonType ok = new ButtonType(sim, ButtonBar.ButtonData.OK_DONE);
        ButtonType nao = new ButtonType("Voltar", ButtonBar.ButtonData.CANCEL_CLOSE);
        d.getDialogPane().getButtonTypes().addAll(nao, ok);
        ((Button) d.getDialogPane().lookupButton(nao)).setDefaultButton(true);
        ((Button) d.getDialogPane().lookupButton(ok)).setDefaultButton(false);
        return d.showAndWait().filter(b -> b == ok).isPresent();
    }
}
