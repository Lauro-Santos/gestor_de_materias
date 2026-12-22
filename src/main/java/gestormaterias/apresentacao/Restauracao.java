package gestormaterias.apresentacao;

import gestormaterias.aplicacao.backup.ServicoDeBackup;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;

/**
 * Restauração de backup (§12): escolhe a pasta, abre backups de outra senha, escolhe o backup, avisa
 * o que se perde e prepara a troca, aplicada ao reabrir. Serve à Administração e à configuração
 * inicial (computador novo).
 */
final class Restauracao {

    private Restauracao() {
    }

    static Path escolherPasta(Contexto c, String titulo) {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle(titulo);
        java.io.File f = dc.showDialog(c.palco);
        return f == null ? null : f.toPath();
    }

    /** Pede a senha dos backups trancados até abrir ou a pessoa seguir sem eles. */
    static CopiasDeSeguranca.Listagem oferecerSenha(Contexto c, CopiasDeSeguranca.Listagem l,
            Function<String, Integer> desbloquear, Supplier<CopiasDeSeguranca.Listagem> listar) {
        while (!l.trancados().isEmpty()) {
            PasswordField senha = new PasswordField();
            VBox corpo = new VBox(12, Ui.texto(l.trancados().size() + " backup(s) estão protegidos por uma senha que este "
                    + "computador não conhece (de outro computador ou de antes de uma troca de senha).", "texto2"),
                    Ui.campo("Senha do backup", senha, null));
            javafx.application.Platform.runLater(senha::requestFocus);
            Optional<Integer> abertos = Dialogos.formulario(c, "Backups protegidos", corpo, "Abrir",
                    () -> desbloquear.apply(senha.getText()));
            if (abertos.isEmpty()) {
                break;
            }
            l = listar.get();
        }
        return l;
    }

    /** Escolhe um backup da listagem, do mais recente ao mais antigo; vazio se desistir. */
    static Optional<ManifestoDeBackup> escolher(Contexto c, CopiasDeSeguranca.Listagem l, String acao) {
        List<CopiasDeSeguranca.BackupEncontrado> lista = new ArrayList<>(l.backups());
        Collections.reverse(lista);
        ListView<CopiasDeSeguranca.BackupEncontrado> v = new ListView<>();
        v.getItems().setAll(lista);
        v.setPrefHeight(300);
        v.setCellFactory(x -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(CopiasDeSeguranca.BackupEncontrado b, boolean vazio) {
                super.updateItem(b, vazio);
                setText(vazio || b == null ? null : c.dataHora(b.manifesto().criadoEm()) + " · "
                        + b.manifesto().tipo().descricao() + " · " + ServicoDeBackup.tamanho(b.tamanhoDoArquivo())
                        + " · " + b.manifesto().documentos().size() + " PDFs"
                        + (b.cifrado() ? "" : " · antigo, sem criptografia"));
            }
        });
        v.setAccessibleText("Backups encontrados");
        if (!lista.isEmpty()) {
            v.getSelectionModel().selectFirst();
        }
        VBox corpo = new VBox(10);
        if (lista.isEmpty()) {
            corpo.getChildren().add(Ui.aviso(Ui.Nivel.ATENCAO, "Nenhum backup encontrado nesta pasta.",
                    "Escolha a pasta que contém a subpasta dos backups, ou a própria subpasta."));
        } else {
            corpo.getChildren().add(v);
        }
        l.ilegiveis().forEach(x -> corpo.getChildren().add(Ui.texto("Ilegível: " + x.arquivo().getFileName() + " — "
                + x.problema(), "dica")));
        l.trancados().forEach(x -> corpo.getChildren().add(Ui.texto("Protegido por outra senha: "
                + x.arquivo().getFileName(), "dica")));
        return Dialogos.formulario(c, "Escolha o backup", corpo, acao, () -> {
            var b = v.getSelectionModel().getSelectedItem();
            if (b == null) {
                throw new gestormaterias.dominio.ErroDeDominio("escolha um backup da lista");
            }
            return b.manifesto();
        });
    }

    /** Restaurar a partir da Administração: exige digitar RESTAURAR e a senha da pessoa. */
    static void naAdministracao(Contexto c, Path pastaConfigurada) {
        Path pasta = pastaConfigurada;
        if (pasta == null || !Dialogos.confirmar(c, "De onde restaurar?", Ui.texto("Pasta configurada: "
                + pastaConfigurada, "texto2"), "Usar a pasta configurada")) {
            pasta = escolherPasta(c, "Pasta dos backups");
            if (pasta == null) {
                return;
            }
        }
        Path p = pasta.equals(pastaConfigurada) ? null : pasta;
        CopiasDeSeguranca.Listagem l = oferecerSenha(c, c.s.backup().listar(c.sessao, p),
                senha -> c.s.backup().desbloquear(c.sessao, p, senha), () -> c.s.backup().listar(c.sessao, p));
        Optional<ManifestoDeBackup> escolhido = escolher(c, l, "Restaurar este backup…");
        if (escolhido.isEmpty()) {
            return;
        }
        ManifestoDeBackup m = escolhido.get();
        TextField palavra = new TextField();
        Label aviso = Ui.texto("O sistema voltará a " + c.dataHora(m.criadoEm()) + ". Tudo o que foi feito depois deixa de "
                + "constar: protocolos, correções, cancelamentos, cadastros, usuários e senhas. Os números protocolados "
                + "depois dessa data ficam livres de novo; confira os documentos físicos e a pasta externa antes de "
                + "protocolar outra vez. O banco atual não é apagado: fica na pasta \"antes-da-restauracao\".", "texto2");
        aviso.setWrapText(true);
        VBox explicacao = new VBox(12, Ui.aviso(Ui.Nivel.ATENCAO, "Restauração de backup", aviso.getText()),
                Ui.campo("Para continuar, digite RESTAURAR", palavra, null));
        Optional<ServicoDeBackup.Preparacao> feita = Dialogos.comSenha(c, "Restaurar o backup de "
                + c.dataHora(m.criadoEm()), explicacao, "Restaurar", senha -> {
                    if (!palavra.getText().strip().equals("RESTAURAR")) {
                        throw new gestormaterias.dominio.ErroDeDominio("digite RESTAURAR, em maiúsculas, para confirmar");
                    }
                    return c.s.backup().prepararRestauracao(c.sessao, senha, p, m.id());
                });
        feita.ifPresent(x -> concluir(c, x));
    }

    /** Computador novo, antes de criar as contas: os usuários e senhas passam a ser os do backup. */
    static void emInstalacaoNova(Contexto c) {
        Path pasta = escolherPasta(c, "Pasta onde estão os backups");
        if (pasta == null) {
            return;
        }
        CopiasDeSeguranca.Listagem l;
        try {
            l = oferecerSenha(c, c.s.backup().listarParaInstalacaoNova(pasta),
                    senha -> c.s.backup().desbloquearEmInstalacaoNova(pasta, senha),
                    () -> c.s.backup().listarParaInstalacaoNova(pasta));
        } catch (RuntimeException e) {
            Dialogos.confirmar(c, "Não foi possível ler a pasta", Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)), "Fechar");
            return;
        }
        Optional<ManifestoDeBackup> escolhido = escolher(c, l, "Restaurar este backup…");
        if (escolhido.isEmpty()) {
            return;
        }
        ManifestoDeBackup m = escolhido.get();
        Dialogos.formulario(c, "Restaurar o backup de " + c.dataHora(m.criadoEm()), Ui.texto("Os dados, com usuários e "
                + "senhas, passam a ser os desse backup. Depois de entrar, defina a senha do backup neste computador "
                + "(Administração › Backup): sem ela, nenhum backup é feito.", "texto2"), "Restaurar",
                () -> c.s.backup().prepararRestauracaoEmInstalacaoNova(pasta, m.id())).ifPresent(x -> concluir(c, x));
    }

    private static void concluir(Contexto c, ServicoDeBackup.Preparacao p) {
        Dialogos.confirmar(c, "Backup conferido", Ui.texto("PDFs recolocados na guarda interna: " + p.pdfsRecuperados()
                + ". A troca do banco é feita agora, ao reabrir; depois, entre de novo.", "texto2"), "Reabrir agora");
        c.reabrir.run();
    }
}
