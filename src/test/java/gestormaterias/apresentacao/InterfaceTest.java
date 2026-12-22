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
    @Order(5)
    void secaoAindaNaoFeitaOrientaAUsarOConsole() throws Exception {
        fx(() -> {
            botao("Acervo de leis").fire();
            return null;
        });
        esperar(() -> textoNaTela().contains("ainda está sendo feita"));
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
