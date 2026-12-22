package gestormaterias.apresentacao;

import gestormaterias.aplicacao.portas.AnalisadorDePdf.ImagemDePagina;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Posicionamento do selo sobre a página (§4): arrastar com o mouse ou mover com as setas
 * (1 mm; com Shift, 10 mm), girar, mudar a escala, posições rápidas da grade e ajuste de uma
 * página só. As medidas seguem {@link PosicaoDoSelo}: canto superior esquerdo do selo já girado,
 * em milímetros, na página como aparece na tela.
 */
final class EditorDoSelo {

    /** Desenha uma página; a tela chama fora da linha da interface. */
    interface Paginas {
        ImagemDePagina desenhar(int pagina);
    }

    private static final double LARGURA_DA_PAGINA = 520;
    private static final List<String> CELULAS = List.of("Topo, esquerda", "Topo, centro", "Topo, direita",
            "Meio, esquerda", "Centro", "Meio, direita", "Base, esquerda", "Base, centro", "Base, direita");

    private final Contexto c;
    private final int paginas;
    private final Paginas desenho;
    private final Consumer<ConfiguracaoDoSelo> mudou;
    private ConfiguracaoDoSelo cfg;
    private int pagina = 1;
    private ImagemDePagina imagem;

    private final ImageView vista = new ImageView();
    private final Pane folha = new Pane();
    private final StackPane selo = new StackPane();
    private final Label rotuloDoSelo = new Label();
    private final Label paginaAtual = new Label();
    private final Label onde = Ui.texto("", "dica");
    private final ComboBox<ModeloDeSelo> modelo = new ComboBox<>();
    private final ToggleGroup rotacao = new ToggleGroup();
    private final Slider escala = new Slider(PosicaoDoSelo.ESCALA_MINIMA, PosicaoDoSelo.ESCALA_MAXIMA, 100);
    private final Label valorDaEscala = new Label();
    private final ComboBox<String> rapida = new ComboBox<>();
    private final RadioButton todas = new RadioButton("Todas as páginas");
    private final RadioButton soEsta = new RadioButton("Só esta página");
    private final Button voltarAoPadrao = Ui.botao("Usar a posição de todas as páginas", this::voltarAoPadrao, "leve");
    private final Button anterior = Ui.botao("‹ Anterior", () -> irPara(pagina - 1), "leve");
    private final Button proxima = Ui.botao("Próxima ›", () -> irPara(pagina + 1), "leve");
    private final VBox erro = new VBox();
    private boolean atualizando;
    private boolean soPadrao;
    private double inicioX, inicioY, inicioEsq, inicioTopo;

    EditorDoSelo(Contexto c, ConfiguracaoDoSelo inicial, int paginas, Paginas desenho,
            Consumer<ConfiguracaoDoSelo> mudou) {
        this.c = c;
        this.cfg = inicial;
        this.paginas = paginas;
        this.desenho = desenho;
        this.mudou = mudou;
    }

    /** Só a posição de todas as páginas (selo padrão de um tipo): sem ajuste por página. */
    EditorDoSelo soPadrao() {
        soPadrao = true;
        return this;
    }

    /** Folha A4 em branco, para posicionar o selo sem um PDF (selo padrão do tipo). */
    static Paginas folhaA4() {
        return p -> {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(595, 842,
                    java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = img.createGraphics();
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, 595, 842);
            g.setColor(new java.awt.Color(0xC8, 0xCF, 0xD8));
            for (int y = 140; y < 760; y += 22) { // linhas de texto, só para referência
                g.fillRect(70, y, 455, 6);
            }
            g.dispose();
            java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
            try {
                javax.imageio.ImageIO.write(img, "png", png);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return new ImagemDePagina(png.toByteArray(), 210, 297);
        };
    }

    Node raiz() {
        vista.setPreserveRatio(true);
        vista.setFitWidth(LARGURA_DA_PAGINA);
        folha.getChildren().addAll(vista, selo);
        folha.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 8, 0, 0, 1);");
        folha.setMaxSize(Pane.USE_PREF_SIZE, Pane.USE_PREF_SIZE);

        rotuloDoSelo.setStyle("-fx-text-fill: #1F3A5F; -fx-font-weight: bold; -fx-font-size: 11px");
        selo.getChildren().add(rotuloDoSelo);
        selo.setStyle("-fx-background-color: rgba(158,193,234,0.55); -fx-border-color: #1F3A5F;"
                + " -fx-border-width: 2; -fx-border-style: segments(6, 3);");
        selo.setCursor(Cursor.MOVE);
        selo.setFocusTraversable(true);
        selo.setAccessibleText("Selo. Arraste, ou use as setas para mover 1 milímetro (com Shift, 10).");
        selo.focusedProperty().addListener((o, a, n) -> selo.setStyle(selo.getStyle()
                .replace(n ? "#1F3A5F;" : "#C9434A;", n ? "#C9434A;" : "#1F3A5F;")));
        selo.setOnMousePressed(e -> {
            selo.requestFocus();
            inicioX = e.getSceneX();
            inicioY = e.getSceneY();
            inicioEsq = esquerdaMm();
            inicioTopo = topoMm();
            e.consume();
        });
        selo.setOnMouseDragged(e -> {
            double porMm = pxPorMm();
            mover(inicioEsq + (e.getSceneX() - inicioX) / porMm, inicioTopo + (e.getSceneY() - inicioY) / porMm,
                    false);
            e.consume();
        });
        selo.setOnMouseReleased(e -> {
            mover(esquerdaMm(), topoMm(), true);
            e.consume();
        });
        selo.setOnKeyPressed(e -> {
            double passo = e.isShiftDown() ? 10 : 1;
            double dx = e.getCode() == KeyCode.LEFT ? -passo : e.getCode() == KeyCode.RIGHT ? passo : 0;
            double dy = e.getCode() == KeyCode.UP ? -passo : e.getCode() == KeyCode.DOWN ? passo : 0;
            if (dx != 0 || dy != 0) {
                mover(esquerdaMm() + dx, topoMm() + dy, true);
                e.consume();
            }
        });

        // controles
        modelo.getItems().setAll(ModeloDeSelo.values());
        modelo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(ModeloDeSelo m) {
                return m == null ? "" : m.descricao();
            }

            @Override
            public ModeloDeSelo fromString(String s) {
                return null;
            }
        });
        modelo.setMaxWidth(Double.MAX_VALUE);
        modelo.valueProperty().addListener((o, a, n) -> {
            if (!atualizando && n != null) {
                aplicar(cfg.comModelo(n));
            }
        });
        HBox giros = new HBox(6);
        for (int graus : new int[] {0, 90, 180, 270}) {
            ToggleButton b = new ToggleButton(graus + "°");
            b.getStyleClass().addAll("leve");
            b.setUserData(graus);
            b.setToggleGroup(rotacao);
            b.setAccessibleText("Girar o selo " + graus + " graus");
            giros.getChildren().add(b);
        }
        rotacao.selectedToggleProperty().addListener((o, a, n) -> {
            if (n == null) {
                a.setSelected(true); // sempre há uma rotação escolhida
                return;
            }
            if (!atualizando) {
                PosicaoDoSelo p = atual();
                trocarPosicao(reposicionar(p, (Integer) n.getUserData(), p.escala()));
            }
        });
        escala.setMajorTickUnit(50);
        escala.setBlockIncrement(10);
        escala.setSnapToTicks(false);
        escala.setAccessibleText("Escala do selo, em porcentagem");
        escala.valueProperty().addListener((o, a, n) -> {
            int v = (int) Math.round(n.doubleValue() / 5) * 5;
            valorDaEscala.setText(v + "%");
            if (!atualizando && !escala.isValueChanging() && v != atual().escala()) {
                trocarPosicao(reposicionar(atual(), atual().rotacao(), v));
            }
        });
        escala.valueChangingProperty().addListener((o, a, mudando) -> {
            int v = (int) Math.round(escala.getValue() / 5) * 5;
            if (!mudando && !atualizando && v != atual().escala()) {
                trocarPosicao(reposicionar(atual(), atual().rotacao(), v));
            }
        });
        rapida.getItems().setAll(CELULAS);
        rapida.setPromptText("Escolher…");
        rapida.setMaxWidth(Double.MAX_VALUE);
        rapida.setOnAction(e -> {
            int i = rapida.getSelectionModel().getSelectedIndex();
            if (!atualizando && i >= 0) {
                PosicaoDoSelo p = atual();
                trocarPosicao(new PosicaoDoSelo(i + 1, p.rotacao(), p.escala()));
            }
        });
        ToggleGroup alcance = new ToggleGroup();
        todas.setToggleGroup(alcance);
        soEsta.setToggleGroup(alcance);
        todas.setSelected(true);
        alcance.selectedToggleProperty().addListener((o, a, n) -> {
            if (n == null) {
                a.setSelected(true);
            }
        });

        VBox controles = new VBox(14,
                Ui.campo("Modelo", modelo, null),
                rotulo("Rotação", giros, "90° = selo em pé, lendo de baixo para cima."),
                rotulo("Escala", new HBox(10, escala, valorDaEscala), null),
                Ui.campo("Posição rápida", rapida, "Encosta na borda, a 10 mm dela."));
        if (!soPadrao) {
            controles.getChildren().add(rotulo("Ao mover, aplicar a", new VBox(6, todas, soEsta), null));
        }
        controles.getChildren().addAll(voltarAoPadrao, erro);
        controles.setPrefWidth(300);
        controles.setMinWidth(260);

        HBox navegacao = new HBox(10, anterior, paginaAtual, proxima);
        navegacao.setVisible(paginas > 1);
        navegacao.setManaged(paginas > 1);
        navegacao.setAlignment(Pos.CENTER);
        VBox esquerda = new VBox(10, navegacao, new StackPane(folha), onde);
        esquerda.setAlignment(Pos.TOP_CENTER);
        HBox raiz = new HBox(28, esquerda, controles);
        raiz.setAlignment(Pos.TOP_LEFT);
        irPara(1);
        return raiz;
    }

    private static Node rotulo(String texto, Node controle, String dica) {
        Label l = new Label(texto);
        l.getStyleClass().add("rotulo");
        l.setLabelFor(controle);
        VBox v = new VBox(6, l, controle);
        if (dica != null) {
            v.getChildren().add(Ui.texto(dica, "dica"));
        }
        return v;
    }

    ConfiguracaoDoSelo configuracao() {
        return cfg;
    }

    int pagina() {
        return pagina;
    }

    private void irPara(int p) {
        if (p < 1 || p > paginas) {
            return;
        }
        pagina = p;
        paginaAtual.setText("Página " + p + " de " + paginas);
        anterior.setDisable(p == 1);
        proxima.setDisable(p == paginas);
        imagem = null;
        selo.setVisible(false);
        vista.setImage(null);
        folha.setPrefSize(LARGURA_DA_PAGINA, LARGURA_DA_PAGINA * 1.414);
        Ui.emSegundoPlano(() -> desenho.desenhar(p), img -> {
            if (p != pagina) {
                return;
            }
            imagem = img;
            vista.setImage(new Image(new ByteArrayInputStream(img.png())));
            folha.setPrefSize(LARGURA_DA_PAGINA, LARGURA_DA_PAGINA * img.alturaMm() / img.larguraMm());
            selo.setVisible(true);
            atualizar();
        }, e -> erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, "A página não pôde ser mostrada.", c.falha(e))));
        atualizar();
    }

    private PosicaoDoSelo atual() {
        return cfg.posicaoDaPagina(pagina);
    }

    private double pxPorMm() {
        return imagem == null ? 1 : LARGURA_DA_PAGINA / imagem.larguraMm();
    }

    /** Largura e altura do selo na tela, já girado, em mm. */
    private double[] tamanhoMm(PosicaoDoSelo p) {
        double l = cfg.modelo().larguraMm() * p.escala() / 100.0;
        double a = cfg.modelo().alturaMm() * p.escala() / 100.0;
        return p.emPe() ? new double[] {a, l} : new double[] {l, a};
    }

    /** Canto superior esquerdo em mm, também para a posição por célula (como o gerador calcula). */
    private double[] cantoMm(PosicaoDoSelo p) {
        if (p.livre()) {
            return new double[] {p.esquerdaMm(), p.topoMm()};
        }
        double[] t = tamanhoMm(p);
        double w = imagem.larguraMm(), h = imagem.alturaMm(), m = PosicaoDoSelo.MARGEM_MM;
        double esq = switch (p.coluna()) {
            case 0 -> m;
            case 1 -> (w - t[0]) / 2;
            default -> w - m - t[0];
        };
        double topo = switch (p.linha()) {
            case 0 -> m;
            case 1 -> (h - t[1]) / 2;
            default -> h - m - t[1];
        };
        return new double[] {esq, topo};
    }

    private double esquerdaMm() {
        return selo.getLayoutX() / pxPorMm();
    }

    private double topoMm() {
        return selo.getLayoutY() / pxPorMm();
    }

    /** Move o selo para (esquerda, topo) em mm, sem sair da página; grava ao soltar. */
    private void mover(double esq, double topo, boolean gravar) {
        if (imagem == null) {
            return;
        }
        PosicaoDoSelo p = atual();
        double[] t = tamanhoMm(p);
        esq = Math.max(0, Math.min(esq, imagem.larguraMm() - t[0]));
        topo = Math.max(0, Math.min(topo, imagem.alturaMm() - t[1]));
        selo.relocate(esq * pxPorMm(), topo * pxPorMm());
        if (gravar) {
            trocarPosicao(PosicaoDoSelo.livre(arredondar(esq), arredondar(topo), p.rotacao(), p.escala()));
        }
    }

    private static double arredondar(double mm) {
        return Math.floor(mm * 10) / 10.0; // para dentro, nunca para fora da página
    }

    /** Nova rotação ou escala mantendo o canto superior esquerdo, sem deixar o selo sair da página. */
    private PosicaoDoSelo reposicionar(PosicaoDoSelo p, int rot, int esc) {
        if (!p.livre() || imagem == null) {
            return p.com(rot, esc);
        }
        PosicaoDoSelo nova = p.com(rot, esc);
        double[] t = tamanhoMm(nova);
        double esq = Math.max(0, Math.min(p.esquerdaMm(), imagem.larguraMm() - t[0]));
        double topo = Math.max(0, Math.min(p.topoMm(), imagem.alturaMm() - t[1]));
        return PosicaoDoSelo.livre(arredondar(esq), arredondar(topo), rot, esc);
    }

    private void trocarPosicao(PosicaoDoSelo p) {
        boolean ajusteDaPagina = soEsta.isSelected() || cfg.ajustes().containsKey(pagina);
        aplicar(ajusteDaPagina ? cfg.comAjuste(pagina, p) : cfg.comPadrao(p));
    }

    private void voltarAoPadrao() {
        aplicar(cfg.semAjuste(pagina));
    }

    private void aplicar(ConfiguracaoDoSelo nova) {
        erro.getChildren().clear();
        cfg = nova;
        atualizar();
        mudou.accept(nova);
    }

    /** Mostra um problema ao gravar (por exemplo, selo que não cabe). */
    void mostrarErro(String texto) {
        erro.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, texto));
    }

    private void atualizar() {
        atualizando = true;
        try {
            PosicaoDoSelo p = atual();
            modelo.setValue(cfg.modelo());
            rotacao.getToggles().forEach(t -> t.setSelected(((Integer) t.getUserData()) == p.rotacao()));
            escala.setValue(p.escala());
            valorDaEscala.setText(p.escala() + "%");
            rapida.getSelectionModel().clearSelection();
            if (!p.livre()) {
                rapida.getSelectionModel().select(p.celula() - 1);
            }
            boolean temAjuste = cfg.ajustes().containsKey(pagina);
            voltarAoPadrao.setVisible(temAjuste);
            voltarAoPadrao.setManaged(temAjuste);
            if (temAjuste) {
                soEsta.setSelected(true);
            }
            rotuloDoSelo.setText(cfg.modelo().descricao().toUpperCase(Locale.ROOT));
            rotuloDoSelo.setRotate(p.emPe() ? -90 : 0);
            if (imagem != null) {
                double[] t = tamanhoMm(p);
                double[] canto = cantoMm(p);
                double porMm = pxPorMm();
                selo.setPrefSize(t[0] * porMm, t[1] * porMm);
                selo.setMinSize(t[0] * porMm, t[1] * porMm);
                selo.setMaxSize(t[0] * porMm, t[1] * porMm);
                selo.relocate(canto[0] * porMm, canto[1] * porMm);
                onde.setText(String.format(Ui.PT_BR, "Selo a %.1f mm da esquerda e %.1f mm do topo · página de %.0f × %.0f mm%s",
                        canto[0], canto[1], imagem.larguraMm(), imagem.alturaMm(),
                        temAjuste ? " · posição só desta página" : ""));
            }
        } finally {
            atualizando = false;
        }
    }
}
