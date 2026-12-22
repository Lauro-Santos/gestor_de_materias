package gestormaterias.apresentacao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

/**
 * Abre a interface gráfica de verdade e percorre a configuração inicial, a entrada e a janela
 * principal. Precisa de tela: no Linux sem monitor, rode com {@code xvfb-run ./gradlew test}.
 * Com {@code -Dtelas=pasta}, salva uma imagem de cada tela para conferência visual.
 */
@EnabledIf("temTela")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class InterfaceTest {

    @TempDir
    static Path pasta;
    static Stage palco;
    static Aplicativo app;

    /**
     * Linux com tela (ou xvfb) e Windows. No macOS o JavaFX precisa da linha principal do processo,
     * que no executor de testes do Gradle está ocupada: a abertura trava (visto no GitHub Actions).
     * Lá a interface é conferida pelo instalador (workflow Instaladores, --verificar-interface).
     */
    static boolean temTela() {
        String so = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (so.startsWith("mac")) {
            return false;
        }
        return !so.startsWith("linux") || System.getenv("DISPLAY") != null;
    }

    @BeforeAll
    static void abrir() throws Exception {
        Preferences.userNodeForPackage(Aplicativo.class).put("tema", "CLARO");
        Platform.startup(() -> { });
        Aplicativo.pastaParaTestes = pasta.resolve("dados");
        app = new Aplicativo();
        fx(() -> {
            palco = new Stage();
            app.start(palco);
            return null;
        });
        esperar(() -> achar(".text-field").isPresent());
    }

    @AfterAll
    static void fechar() throws Exception {
        if (app != null) {
            fx(() -> {
                palco.close();
                app.stop();
                return null;
            });
        }
        Preferences.userNodeForPackage(Aplicativo.class).remove("tema");
    }

    @Test
    @Order(1)
    void configuracaoInicialCriaAsContas() throws Exception {
        foto("1-configuracao-inicial");
        fx(() -> {
            List<TextField> campos = campos();
            String[] valores = {"suporte", "Suporte Técnico", "SenhaSuporte1", "SenhaSuporte1",
                    "secretaria", "Secretaria", "SenhaSecret1", "SenhaSecret1"};
            for (int i = 0; i < valores.length; i++) {
                campos.get(i).setText(valores[i]);
            }
            botao("Criar as contas").fire();
            return null;
        });
        esperar(() -> botaoOpcional("Entrar").isPresent());
        foto("2-entrar");
    }

    @Test
    @Order(2)
    void senhaErradaMostraOMotivoENaoEntra() throws Exception {
        fx(() -> {
            List<TextField> campos = campos();
            campos.get(0).setText("secretaria");
            campos.get(1).setText("errada-123");
            botao("Entrar").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("senha") && botaoOpcional("Entrar").map(b -> !b.isDisabled()).orElse(false));
        assertTrue(botaoOpcional("Entrar").isPresent(), "continua na entrada");
    }

    @Test
    @Order(3)
    void entraEMostraOInicio() throws Exception {
        fx(() -> {
            List<TextField> campos = campos();
            campos.get(0).setText("secretaria");
            campos.get(1).setText("SenhaSecret1");
            botao("Entrar").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("Últimos protocolos"));
        String tela = textoNaTela();
        assertTrue(tela.contains("Próximo protocolo geral"));
        assertTrue(tela.contains("001/"), "o primeiro número do exercício");
        assertTrue(tela.contains("Dados da Câmara não preenchidos"));
        assertTrue(tela.contains("Administração"), "administrador vê a gestão");
        assertEquals("Protocola — Secretaria", fx(() -> palco.getTitle()));
        foto("3-inicio");
    }

    @Test
    @Order(4)
    void temaEscuroTrocaAsCores() throws Exception {
        fx(() -> {
            app.contexto().tema.escolher(Tema.Escolha.ESCURO, palco.getScene());
            return null;
        });
        assertTrue(fx(() -> palco.getScene().getStylesheets().get(0).endsWith("escuro.css")));
        foto("4-inicio-escuro");
        fx(() -> {
            app.contexto().tema.escolher(Tema.Escolha.CLARO, palco.getScene());
            return null;
        });
    }

    @Test
    @Order(6)
    void protocolaEmQuatroPassosComOSeloMovidoPeloTeclado() throws Exception {
        Contexto c = app.contexto();
        var se = c.sessao;
        int ano = c.s.materias().exercicioAtual();
        c.s.instituicao().alterar(se, new gestormaterias.dominio.instituicao.DadosInstitucionais(
                "Câmara Municipal de Exemplo", "Secretaria Legislativa", "Exemplo", "PI", null, null,
                java.util.EnumSet.of(gestormaterias.dominio.instituicao.CampoDoSelo.INSTITUICAO)));
        c.s.tipos().cadastrar(se, "Projeto de Lei", "PL", null);
        c.s.autores().cadastrar(se, ano, "Vereadora Ana Lima", gestormaterias.dominio.cadastros.NaturezaAutor.PESSOA);
        Path pdf = gestormaterias.infraestrutura.pdf.Pdfs.comTexto(pasta.resolve("projeto.pdf"), """
                PROJETO DE LEI
                Institui a Semana Municipal da Leitura nas escolas.
                Art. 1º Fica instituída a Semana Municipal da Leitura.
                Vereadora Ana Lima""", "Art. 2º Esta lei entra em vigor na data de sua publicação.");
        var r = c.s.rascunhos().importar(se, pdf).rascunho();

        fx(() -> {
            c.rascunhoParaAbrir = r.id();
            botao("Protocolar matéria").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("O PDF importado"));
        foto("5-protocolar-arquivo");

        fx(() -> {
            botao("Próximo: Dados").fire();
            return null;
        });
        esperar(() -> botaoOpcional("Sugerir a partir do texto do PDF").isPresent());
        fx(() -> {
            botao("Sugerir a partir do texto do PDF").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("Sugestões do PDF"));
        fx(() -> {
            palco.getScene().getRoot().lookupAll(".button").stream()
                    .filter(n -> n instanceof Button b && "Usar".equals(b.getText())).map(n -> (Button) n)
                    .toList().forEach(Button::fire);
            return null;
        });
        foto("6-protocolar-dados");

        fx(() -> {
            botao("Próximo: Selo").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("mm do topo"));
        foto("7-protocolar-selo");
        // seta para baixo com Shift: 10 mm; o selo passa a ter posição livre, gravada no rascunho
        fx(() -> {
            Node selo = palco.getScene().getRoot().lookupAll("*").stream()
                    .filter(n -> n.getAccessibleText() != null && n.getAccessibleText().startsWith("Selo."))
                    .findFirst().orElseThrow();
            selo.requestFocus();
            javafx.event.Event.fireEvent(selo, new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.DOWN, true, false,
                    false, false));
            return null;
        });
        esperar(() -> c.s.rascunhos().buscar(se, r.id()).orElseThrow().selo().padrao().livre());
        var posicao = c.s.rascunhos().buscar(se, r.id()).orElseThrow().selo().padrao();
        assertEquals(20.0, posicao.topoMm(), 0.11, "a 10 mm do topo, mais 10 mm");

        fx(() -> {
            botao("Próximo: Conferir e protocolar").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("Confira antes de protocolar")
                && textoNaTela().contains("Nenhuma ementa semelhante"));
        foto("8-protocolar-conferir");
        fx(() -> {
            ((Button) palco.getScene().getRoot().lookup("#protocolar")).fire();
            return null;
        });
        // Primeiro protocolo do ano e alerta real de sobreposição da página 2.
        var alertaVisto = new java.util.concurrent.atomic.AtomicBoolean();
        long fim = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!fx(() -> textoNaTela().contains("Matéria protocolada")) && System.nanoTime() < fim) {
            fx(() -> {
                javafx.stage.Window.getWindows().stream()
                        .filter(w -> w != palco && w.getScene() != null
                                && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane)
                        .map(w -> (javafx.scene.control.DialogPane) w.getScene().getRoot()).findFirst()
                        .ifPresent(d -> {
                            String mensagem = textoDe(d);
                            if (mensagem.contains("Possível sobreposição do selo")) {
                                assertTrue(mensagem.contains("páginas 2"), mensagem);
                                alertaVisto.set(true);
                            }
                            d.getButtonTypes().stream()
                                    .filter(b -> b.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.OK_DONE)
                                    .findFirst().ifPresent(b -> ((Button) d.lookupButton(b)).fire());
                        });
                return null;
            });
            Thread.sleep(200);
        }
        esperar(() -> textoNaTela().contains("Matéria protocolada"));
        assertTrue(alertaVisto.get(), "a interface avisou sobre a página ocupada antes do protocolo");
        foto("9-protocolada");
        var materias = c.s.materias().listar(se, ano);
        assertEquals(1, materias.size());
        var v = materias.get(0).vigente();
        assertEquals("Institui a Semana Municipal da Leitura nas escolas.", v.ementa());
        assertEquals(gestormaterias.dominio.selo.FormaDeEntrega.SELO, v.formaDeEntrega());
        assertTrue(v.selo().padrao().livre(), "o selo saiu onde a pessoa o deixou");
        assertTrue(textoNaTela().contains(v.identificacao()));

        // o selo do PDF protocolado está onde o editor mostrava: 125 mm da esquerda, 20 mm do topo
        Path protocolado = c.s.rascunhos().caminhoDoPdf(se, v.documentoProtocolado());
        var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                new gestormaterias.infraestrutura.pdf.AnalisadorPdfBox().desenharPagina(protocolado, 1, 72f).png()));
        double px = 72 / 25.4;
        assertTrue(escuros(img, 126 * px, 21 * px, 198 * px, 34 * px) > 50, "selo dentro do retângulo esperado");
        assertEquals(0, escuros(img, 126 * px, 3 * px, 198 * px, 18 * px), "nada acima do selo");
        assertEquals(0, escuros(img, 126 * px, 37 * px, 198 * px, 55 * px), "nada abaixo do selo");
    }

    @Test
    @Order(7)
    void pesquisaAbreCorrigeECancelaAMateria() throws Exception {
        Contexto c = app.contexto();
        var se = c.sessao;
        int ano = c.s.materias().exercicioAtual();
        String id = c.s.materias().listar(se, ano).get(0).vigente().identificacao();
        navegar("Matérias");
        esperar(() -> textoNaTela().contains("1 matéria") && textoNaTela().contains(id));
        fx(() -> {
            campos().get(0).setText("leitura");
            botao("Pesquisar").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("1 matéria") && textoNaTela().contains("Semana Municipal")
                && textoNaTela().contains("palavras \"leitura\"") && achar(".table-view").isPresent());
        foto("10-materias");
        fx(() -> {
            ((javafx.scene.control.TableView<?>) palco.getScene().getRoot().lookup(".table-view"))
                    .getSelectionModel().select(0);
            botao("Ver a matéria").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("Versão 1 (vigente)"));
        foto("11-materia");

        fx(() -> {
            botao("Corrigir").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("Motivo da correção"));
        fx(() -> {
            var areas = palco.getScene().getRoot().lookupAll(".text-area").stream()
                    .map(n -> (javafx.scene.control.TextArea) n).toList();
            areas.get(0).setText("Ementa digitada sem a palavra municipal das escolas.");
            areas.get(1).setText("Institui a Semana Municipal da Leitura nas escolas municipais.");
            return null;
        });
        foto("12-corrigir");
        semEsperar("Corrigir…");
        var senha = esperarDialogo("Confirme com a sua senha");
        fx(() -> {
            camposDe(senha).get(0).setText("SenhaSecret1");
            return null;
        });
        confirmarDialogo(senha);
        var sobreposicao = esperarDialogo("Possível sobreposição do selo");
        assertTrue(fx(() -> textoDe(sobreposicao).contains("páginas 2")));
        confirmarDialogo(sobreposicao);
        esperar(() -> textoNaTela().contains("Versão 2 (vigente)"));
        assertEquals("Institui a Semana Municipal da Leitura nas escolas municipais.",
                c.s.materias().listar(se, ano).get(0).vigente().ementa());
        assertTrue(textoNaTela().contains("Ementa digitada sem a palavra"), "o motivo aparece na versão");

        semEsperar("Cancelar a matéria");
        var cancelar = esperarDialogo("O cancelamento é definitivo");
        fx(() -> {
            var cs = camposDe(cancelar);
            cs.get(0).setText("Protocolada em duplicidade, por engano.");
            cs.get(1).setText("SenhaSecret1");
            return null;
        });
        confirmarDialogo(cancelar);
        esperar(() -> textoNaTela().contains("Cancelada em"));
        assertEquals(gestormaterias.dominio.materias.EstadoMateria.CANCELADA,
                c.s.materias().listar(se, ano).get(0).estado());
        foto("13-materia-cancelada");
    }

    @Test
    @Order(8)
    void cadastraTipoPelaTela() throws Exception {
        navegar("Tipos e autores");
        esperar(() -> textoNaTela().contains("Projeto de Lei"));
        semEsperar("Cadastrar tipo");
        var d = esperarDialogo("Cadastrar tipo de matéria");
        fx(() -> {
            var cs = camposDe(d);
            cs.get(0).setText("Requerimento");
            cs.get(1).setText("REQ");
            return null;
        });
        confirmarDialogo(d);
        esperar(() -> textoNaTela().contains("Requerimento"));
        Contexto c = app.contexto();
        assertTrue(c.s.tipos().listar(c.sessao, false).stream().anyMatch(t -> t.nome().equals("Requerimento")));
        foto("14-tipos");
    }

    @Test
    @Order(9)
    void cadastraLeiNoAcervo() throws Exception {
        navegar("Acervo de leis");
        esperar(() -> textoNaTela().contains("O acervo está vazio"));
        semEsperar("Cadastrar lei");
        var d = esperarDialogo("Cadastrar lei");
        fx(() -> {
            ((TextField) d.lookup("#lei-numero")).setText("12");
            ((TextField) d.lookup("#lei-ano")).setText("2020");
            ((javafx.scene.control.TextArea) d.lookup("#lei-ementa")).setText("Dispõe sobre a coleta seletiva de lixo.");
            return null;
        });
        confirmarDialogo(d);
        esperar(() -> textoNaTela().contains("coleta seletiva") && textoNaTela().contains("1 lei"));
        Contexto c = app.contexto();
        assertEquals(1, c.s.acervo().quantidade(c.sessao));
        foto("15-acervo");
    }

    @Test
    @Order(10)
    void geraOLivroGeralEmPdf() throws Exception {
        navegar("Relatórios");
        esperar(() -> textoNaTela().contains("Livro geral de protocolos"));
        foto("16-relatorios");
        Platform.runLater(() -> palco.getScene().getRoot().lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && "Gerar…".equals(b.getText())).map(n -> (Button) n).findFirst()
                .orElseThrow().fire());
        var d = esperarDialogo("Formato");
        confirmarDialogo(d);
        var gravado = esperarDialogo("Relatório gravado");
        fecharDialogo(gravado);
        Path relatorios = app.contexto().pasta.resolve("relatorios");
        try (var arquivos = Files.list(relatorios)) {
            assertTrue(arquivos.anyMatch(p -> p.getFileName().toString().startsWith("Livro geral de protocolos")
                    && p.toString().endsWith(".pdf")));
        }
    }

    @Test
    @Order(11)
    void administracaoMostraAsSecoesEFazBackup() throws Exception {
        Contexto c = app.contexto();
        Path destino = Files.createDirectories(pasta.resolve("backups"));
        c.s.backup().configurarPasta(c.sessao, destino);
        c.s.backup().definirSenhaDoBackup(c.sessao, "SenhaSecret1", "frase longa do backup", "frase longa do backup");
        navegar("Administração");
        esperar(() -> textoNaTela().contains("Criar usuário") && textoNaTela().contains("secretaria"));
        foto("17-admin-usuarios");
        aba("Dados da Câmara");
        esperar(() -> textoNaTela().contains("Câmara Municipal de Exemplo") && textoNaTela().contains("Fuso horário"));
        foto("18-admin-camara");
        aba("Backup");
        esperar(() -> botaoOpcional("Fazer backup agora…").map(b -> !b.isDisabled()).orElse(false));
        semEsperar("Fazer backup agora…");
        var tipo = esperarDialogo("Incremental");
        confirmarDialogo(tipo);
        esperar(() -> textoNaTela().contains("gravado e conferido"));
        foto("19-admin-backup");
        aba("Pasta externa");
        esperar(() -> textoNaTela().contains("não configurada"));
        aba("Auditoria");
        esperar(() -> textoNaTela().contains("registro(s), mais recentes primeiro"));
        foto("20-admin-auditoria");
        aba("Pesquisa e alertas");
        esperar(() -> textoNaTela().contains("Alerta de ementas semelhantes"));
    }

    @Test
    @Order(12)
    void restauraOBackupEReabre() throws Exception {
        Contexto c = app.contexto();
        c.s.tipos().cadastrar(c.sessao, "Indicação", "IND", null); // depois do backup: some na restauração
        aba("Backup");
        esperar(() -> botaoOpcional("Restaurar um backup…").isPresent());
        semEsperar("Restaurar um backup…");
        confirmarDialogo(esperarDialogo("Pasta configurada"));
        confirmarDialogo(esperarDialogo("Escolha o backup"));
        var aviso = esperarDialogo("digite RESTAURAR");
        fx(() -> {
            var cs = camposDe(aviso);
            cs.get(0).setText("RESTAURAR");
            cs.get(1).setText("SenhaSecret1");
            return null;
        });
        confirmarDialogo(aviso);
        confirmarDialogo(esperarDialogo("Backup conferido"));
        esperar(() -> botaoOpcional("Entrar").isPresent());
        fx(() -> {
            List<TextField> campos = campos();
            campos.get(0).setText("secretaria");
            campos.get(1).setText("SenhaSecret1");
            botao("Entrar").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("Últimos protocolos"));
        Contexto novo = app.contexto();
        var tipos = novo.s.tipos().listar(novo.sessao, true).stream().map(t -> t.nome()).toList();
        assertTrue(tipos.contains("Requerimento"), "o que havia no backup volta");
        assertTrue(!tipos.contains("Indicação"), "o que veio depois do backup some");
    }

    private static int escuros(java.awt.image.BufferedImage img, double x0, double y0, double x1, double y1) {
        int n = 0;
        for (int y = (int) y0; y < (int) y1; y++) {
            for (int x = (int) x0; x < (int) x1; x++) {
                int rgb = img.getRGB(x, y);
                if (((rgb >> 16) & 0xFF) + ((rgb >> 8) & 0xFF) + (rgb & 0xFF) < 600) {
                    n++;
                }
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ diálogos

    /** Dispara sem esperar: o botão abre um diálogo modal, que segura a linha da interface. */
    static void semEsperar(String botao) {
        Platform.runLater(() -> botao(botao).fire());
    }

    static java.util.Optional<javafx.scene.control.DialogPane> dialogo() {
        return javafx.stage.Window.getWindows().stream()
                .filter(w -> w != palco && w.isShowing() && w.getScene() != null
                        && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane)
                .map(w -> (javafx.scene.control.DialogPane) w.getScene().getRoot()).reduce((a, b) -> b);
    }

    /** Espera um diálogo com o texto e devolve-o. */
    static javafx.scene.control.DialogPane esperarDialogo(String texto) throws Exception {
        esperar(() -> dialogo().map(d -> textoDe(d).contains(texto)).orElse(false));
        return fx(() -> dialogo().orElseThrow());
    }

    static String textoDe(Node raiz) {
        StringBuilder sb = new StringBuilder();
        raiz.lookupAll("*").forEach(n -> {
            if (n instanceof Labeled l && l.getText() != null) {
                sb.append(l.getText()).append('\n');
            } else if (n instanceof javafx.scene.text.Text t && t.getText() != null) {
                sb.append(t.getText()).append('\n');
            }
        });
        return sb.toString();
    }

    /** Aperta o botão de confirmar do diálogo aberto (sem esperar, pois pode abrir outro). */
    static void confirmarDialogo(javafx.scene.control.DialogPane d) {
        Platform.runLater(() -> d.getButtonTypes().stream()
                .filter(b -> b.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.OK_DONE).findFirst()
                .ifPresent(b -> ((Button) d.lookupButton(b)).fire()));
    }

    static void fecharDialogo(javafx.scene.control.DialogPane d) {
        Platform.runLater(() -> d.getButtonTypes().stream()
                .filter(b -> b.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE).findFirst()
                .ifPresent(b -> ((Button) d.lookupButton(b)).fire()));
    }

    static List<javafx.scene.control.TextInputControl> camposDe(Node raiz) {
        return raiz.lookupAll("*").stream().filter(n -> n instanceof javafx.scene.control.TextInputControl
                && n.isVisible() && !(n.getParent() instanceof javafx.scene.control.ComboBoxBase))
                .map(n -> (javafx.scene.control.TextInputControl) n).toList();
    }

    static void navegar(String secao) throws Exception {
        fx(() -> {
            botao(secao).fire();
            return null;
        });
    }

    static void aba(String nome) throws Exception {
        fx(() -> {
            javafx.scene.control.TabPane abas = (javafx.scene.control.TabPane) palco.getScene().getRoot()
                    .lookup(".tab-pane");
            abas.getTabs().stream().filter(t -> t.getText().equals(nome)).findFirst()
                    .ifPresent(t -> abas.getSelectionModel().select(t));
            return null;
        });
    }

    // ------------------------------------------------------------------ apoio

    static <T> T fx(Callable<T> c) throws Exception {
        CompletableFuture<T> f = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                f.complete(c.call());
            } catch (Throwable e) {
                f.completeExceptionally(e);
            }
        });
        return f.get(30, TimeUnit.SECONDS);
    }

    static void esperar(Callable<Boolean> condicao) throws Exception {
        long fim = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < fim) {
            if (fx(condicao)) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("a tela não chegou ao estado esperado; texto na tela: " + fx(InterfaceTest::textoNaTela));
    }

    static java.util.Optional<Node> achar(String seletor) {
        return java.util.Optional.ofNullable(palco.getScene()).map(Scene::getRoot).map(r -> r.lookup(seletor));
    }

    static List<TextField> campos() {
        return palco.getScene().getRoot().lookupAll(".text-field").stream()
                .filter(n -> n instanceof TextField && n.isVisible()).map(n -> (TextField) n).toList();
    }

    static java.util.Optional<Button> botaoOpcional(String texto) {
        return palco.getScene().getRoot().lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && (texto.equals(b.getText()) || texto.equals(b.getAccessibleText())))
                .map(n -> (Button) n).findFirst();
    }

    static Button botao(String texto) {
        return botaoOpcional(texto).orElseThrow(() -> new AssertionError("botão não encontrado: " + texto));
    }

    static String textoNaTela() {
        StringBuilder sb = new StringBuilder();
        palco.getScene().getRoot().lookupAll("*").forEach(n -> {
            if (n instanceof Labeled l && l.getText() != null) {
                sb.append(l.getText()).append('\n');
            } else if (n instanceof javafx.scene.text.Text t && t.getText() != null) {
                sb.append(t.getText()).append('\n');
            }
        });
        return sb.toString();
    }

    static void foto(String nome) throws Exception {
        String destino = System.getProperty("telas");
        if (destino == null) {
            return;
        }
        Thread.sleep(300);
        WritableImage img = fx(() -> palco.getScene().snapshot(null));
        assertNotNull(img);
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader pr = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                b.setRGB(x, y, pr.getArgb(x, y));
            }
        }
        Path d = Path.of(destino);
        Files.createDirectories(d);
        ImageIO.write(b, "png", d.resolve(nome + ".png").toFile());
    }
}
