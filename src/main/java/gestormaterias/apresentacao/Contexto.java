package gestormaterias.apresentacao;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.ErroDeDominio;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** O que todas as telas compartilham: a janela, os serviços, a sessão e o tema. */
final class Contexto {

    final Stage palco;
    final Scene cena;
    final Sistema sistema;
    final Servicos s;
    final Path pasta;
    final Tema tema;
    final List<Ui.Aviso> avisosDaAbertura = new ArrayList<>();
    Sessao sessao;
    /** Rascunho que a tela Protocolar deve abrir (vindo do Início); ela o consome. */
    String rascunhoParaAbrir;
    javafx.application.HostServices servicosDoSistema;
    /** Abre uma seção da janela principal (definido por ela). */
    java.util.function.Consumer<String> navegar = chave -> { };
    /** Relê o nome da Câmara na barra lateral, depois de alterar os Dados da Câmara. */
    Runnable atualizarNomeDaCamara = () -> { };
    /** Fecha e abre de novo a pasta de dados (aplica uma restauração de backup preparada). */
    Runnable reabrir = () -> { };

    void irPara(String chave) {
        navegar.accept(chave);
    }

    Contexto(Stage palco, Scene cena, Sistema sistema, Path pasta, Tema tema) {
        this.palco = palco;
        this.cena = cena;
        this.sistema = sistema;
        this.s = sistema.servicos();
        this.pasta = pasta;
        this.tema = tema;
    }

    /** Texto do erro para a tela; o que não é regra de negócio vai também para o log técnico. */
    String falha(Throwable e) {
        if (!(e instanceof ErroDeDominio)) {
            sistema.registroTecnico().erro("interface.erro_inesperado", null, e);
        }
        return Ui.mensagem(e);
    }

    /** Abre o arquivo no programa padrão do sistema (leitor de PDF, explorador de arquivos). */
    void abrir(Path arquivo) {
        if (servicosDoSistema != null) {
            servicosDoSistema.showDocument(arquivo.toUri().toString());
        }
    }

    String dataHora(Instant i) {
        return s.calendario().local(i).format(Ui.DATA_HORA);
    }

    String diaHora(Instant i) {
        return s.calendario().local(i).format(Ui.DIA_HORA);
    }
}
