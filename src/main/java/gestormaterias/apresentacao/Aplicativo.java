package gestormaterias.apresentacao;

import gestormaterias.PastaDeDados;
import gestormaterias.Sistema;
import java.nio.file.Path;
import java.util.prefs.Preferences;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Interface gráfica do Protocola (§11). Abre a pasta de dados, faz as tarefas de abertura e
 * conduz à configuração inicial, à entrada e à janela principal.
 */
public final class Aplicativo extends Application {

    private record Aberto(Sistema sistema, java.util.List<Ui.Aviso> avisos) {
    }

    /** Pasta de dados usada pelos testes da interface, que não passam pelo {@code launch}. */
    static Path pastaParaTestes;

    /**
     * Conferência do instalador (workflow Instaladores): {@code --verificar-interface arquivo} abre a
     * janela, anota no arquivo a tela a que chegou e a pasta de dados, e fecha. Serve porque, no
     * Windows, o aplicativo gráfico não tem console onde escrever.
     */
    static final String VERIFICAR = "--verificar-interface";

    private Path verificacao;
    private Sistema sistema;
    private Contexto contexto;
    private Stage palco;
    private Scene cena;
    private Tema tema;

    @Override
    public void start(Stage palco) {
        this.palco = palco;
        this.tema = new Tema(Preferences.userNodeForPackage(Aplicativo.class));
        cena = new Scene(carregando("Abrindo o Protocola…"), 1280, 820);
        tema.aplicar(cena);
        Platform.getPreferences().colorSchemeProperty().addListener((o, a, n) -> tema.aplicar(cena));
        palco.setTitle("Protocola");
        palco.getIcons().addAll(imagem("icone-32.png"), imagem("icone-256.png"));
        palco.setMinWidth(1024);
        palco.setMinHeight(680);
        palco.setScene(cena);
        palco.show();

        java.util.List<String> argumentos = new java.util.ArrayList<>(
                getParameters() == null ? java.util.List.of() : getParameters().getRaw());
        int i = argumentos.indexOf(VERIFICAR);
        if (i >= 0 && i + 1 < argumentos.size()) {
            verificacao = Path.of(argumentos.get(i + 1));
            argumentos.subList(i, i + 2).clear();
        }
        Path pasta = pastaParaTestes != null ? pastaParaTestes
                : PastaDeDados.resolver(argumentos.toArray(String[]::new));
        abrir(pasta);
    }

    /** Abre o banco (aplicando uma restauração agendada) e faz as tarefas de abertura. */
    private void abrir(Path pasta) {
        Ui.emSegundoPlano(() -> {
            Sistema aberto = Sistema.abrir(pasta);
            try {
                return new Aberto(aberto, Abertura.executar(aberto));
            } catch (RuntimeException e) {
                aberto.close();
                throw e;
            }
        }, r -> {
            sistema = r.sistema();
            contexto = new Contexto(palco, cena, sistema, pasta, tema);
            contexto.servicosDoSistema = getHostServices();
            contexto.reabrir = () -> reabrir(pasta);
            contexto.avisosDaAbertura.addAll(r.avisos());
            mostrarEntrada();
            verificado("ok: " + (contexto.s.identidade().precisaConfiguracaoInicial() ? "configuração inicial"
                    : "entrar"), pasta);
        }, e -> {
            cena.setRoot(TelaDeErro.criar("Não foi possível abrir o Protocola", Ui.mensagem(e)
                    + "\n\nPasta de dados: " + pasta, palco::close));
            verificado("falha: " + Ui.mensagem(e), pasta);
        });
    }

    /** Depois de preparar uma restauração: fecha o banco e abre de novo, o que aplica a troca. */
    private void reabrir(Path pasta) {
        cena.setRoot(carregando("Aplicando a restauração do backup…"));
        Sistema antigo = sistema;
        sistema = null;
        Ui.emSegundoPlano(() -> {
            antigo.close();
            return Boolean.TRUE;
        }, x -> abrir(pasta), e -> abrir(pasta));
    }

    private void verificado(String resultado, Path pasta) {
        if (verificacao == null) {
            return;
        }
        try {
            java.nio.file.Files.writeString(verificacao, "Interface: " + resultado + "\nVersão: " + Sistema.versao()
                    + "\nIdioma: " + java.time.LocalDate.of(2026, 12, 22).format(
                            java.time.format.DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Ui.PT_BR))
                    + " · " + String.format(Ui.PT_BR, "%.1f", 1.5)
                    + "\nPasta de dados: " + pasta + "\n", java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            Platform.exit();
        }
    }

    /** Configuração inicial (banco novo) ou tela de entrada. */
    void mostrarEntrada() {
        contexto.sessao = null;
        palco.setTitle("Protocola");
        if (contexto.s.identidade().precisaConfiguracaoInicial()) {
            trocar(new TelaConfiguracaoInicial(contexto, this::mostrarEntrada).raiz());
        } else {
            trocar(new TelaEntrar(contexto, this::mostrarPrincipal).raiz());
        }
    }

    void mostrarPrincipal() {
        palco.setTitle("Protocola — " + contexto.sessao.nome());
        trocar(new JanelaPrincipal(contexto, this::mostrarEntrada).raiz());
    }

    private void trocar(Parent raiz) {
        cena.setRoot(raiz);
    }

    Contexto contexto() {
        return contexto;
    }

    @Override
    public void stop() {
        if (sistema != null) {
            sistema.close();
        }
    }

    static Parent carregando(String texto) {
        ProgressIndicator p = new ProgressIndicator();
        p.setMaxSize(40, 40);
        VBox v = new VBox(16, p, Ui.texto(texto, "texto2"));
        v.setAlignment(Pos.CENTER);
        StackPane raiz = new StackPane(v);
        raiz.getStyleClass().add("conteudo");
        return raiz;
    }

    static Image imagem(String nome) {
        return new Image(java.util.Objects.requireNonNull(Aplicativo.class.getResourceAsStream(nome), nome));
    }
}
