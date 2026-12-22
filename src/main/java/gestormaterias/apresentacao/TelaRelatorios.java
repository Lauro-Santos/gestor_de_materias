package gestormaterias.apresentacao;

import gestormaterias.aplicacao.relatorios.FiltroDoRelatorioDeAuditoria;
import gestormaterias.aplicacao.relatorios.Periodo;
import gestormaterias.aplicacao.relatorios.TipoDeRelatorio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Relatórios (§11): um cartão por relatório, em PDF, CSV ou XLSX. */
final class TelaRelatorios {

    private final Contexto c;

    TelaRelatorios(Contexto c) {
        this.c = c;
    }

    private static String explicacao(TipoDeRelatorio t) {
        return switch (t) {
            case LIVRO_GERAL -> "Todas as matérias do exercício pela ordem do protocolo geral.";
            case CANCELADAS -> "Matérias canceladas, com data e motivo.";
            case POR_TIPO -> "Matérias agrupadas por tipo, com totais.";
            case POR_AUTOR -> "Matérias agrupadas por autor; coautoria conta para cada autor.";
            case PRODUCAO_MENSAL -> "Quantidade de matérias por mês e por tipo.";
            case RESULTADO_DA_PESQUISA -> "Exporte a partir da tela Matérias, com os filtros da pesquisa.";
            case CORRECOES -> "Correções feitas: campos alterados, motivo e quem corrigiu.";
            case REUTILIZACOES -> "Números escolhidos manualmente (reutilização), com o motivo.";
            case AUDITORIA -> "Registro de auditoria: quem fez o quê e quando (administrador e suporte).";
        };
    }

    Node raiz() {
        VBox raiz = new VBox(18);
        raiz.setPadding(new Insets(28, 32, 28, 32));
        raiz.getChildren().add(Ui.titulo("Relatórios"));
        if (!c.s.identidade().pode(c.sessao, Permissao.EXPORTAR)) {
            raiz.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "Sem permissão.",
                    "Sua conta não tem permissão para exportar relatórios."));
            return raiz;
        }
        raiz.getChildren().add(Ui.texto("Escolha o relatório. Os arquivos vão para a pasta que você indicar e nunca "
                + "sobrescrevem outro.", "texto2"));
        FlowPane cartoes = new FlowPane(16, 16);
        for (TipoDeRelatorio t : TipoDeRelatorio.values()) {
            if (t == TipoDeRelatorio.AUDITORIA && !c.sessao.papel().gestor()) {
                continue;
            }
            VBox cartao = Ui.cartao(Ui.texto(t.titulo(), "subtitulo"), Ui.texto(explicacao(t), "texto2"));
            cartao.setPrefWidth(340);
            cartao.setMinHeight(150);
            if (t == TipoDeRelatorio.RESULTADO_DA_PESQUISA) {
                cartao.getChildren().add(Ui.botao("Ir para Matérias", () -> c.irPara("materias"), "leve"));
            } else {
                cartao.getChildren().add(Ui.botao("Gerar…", () -> gerar(t), "leve"));
            }
            cartoes.getChildren().add(cartao);
        }
        raiz.getChildren().add(cartoes);
        return raiz;
    }

    private void gerar(TipoDeRelatorio t) {
        if (t == TipoDeRelatorio.AUDITORIA) {
            auditoria();
            return;
        }
        int atual = c.s.materias().exercicioAtual();
        ComboBox<String> ano = new ComboBox<>();
        ano.getItems().add("Todos");
        for (int a = atual; a >= atual - 15; a--) {
            ano.getItems().add(String.valueOf(a));
        }
        ano.setValue(String.valueOf(atual));
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(12);
        int i = 0;
        if (t != TipoDeRelatorio.REUTILIZACOES) {
            g.addRow(i++, Ui.texto("Exercício", "rotulo"), ano);
        }
        DatePicker de = Dialogos.data(null);
        DatePicker ate = Dialogos.data(null);
        boolean comPeriodo = t == TipoDeRelatorio.CORRECOES || t == TipoDeRelatorio.REUTILIZACOES;
        if (comPeriodo) {
            HBox p = new HBox(8, de, Ui.texto("até", "texto2"), ate);
            p.setAlignment(Pos.CENTER_LEFT);
            g.addRow(i++, Ui.texto(t == TipoDeRelatorio.CORRECOES ? "Correções de" : "Números escolhidos de", "rotulo"), p);
        }
        Dialogos.exportar(c, t.titulo(), g, d -> {
            FiltroDeMaterias f = "Todos".equals(ano.getValue()) || t == TipoDeRelatorio.REUTILIZACOES
                    ? FiltroDeMaterias.todas() : FiltroDeMaterias.doExercicio(Integer.parseInt(ano.getValue()));
            if (t == TipoDeRelatorio.CORRECOES) {
                f = f.comSituacao(SituacaoNaPesquisa.TODAS);
            }
            Periodo periodo = comPeriodo ? new Periodo(de.getValue(), ate.getValue()) : Periodo.todo();
            return c.s.relatorios().exportar(c.sessao, t, f, periodo, d.formato(), d.pasta(), d.separador());
        });
    }

    private void auditoria() {
        DatePicker de = Dialogos.data(null);
        DatePicker ate = Dialogos.data(null);
        ComboBox<String> usuario = new ComboBox<>();
        usuario.getItems().add("Todos");
        List<Usuario> usuarios = c.s.identidade().listar(c.sessao);
        usuarios.forEach(u -> usuario.getItems().add(u.nome() + " (" + u.login() + ")"));
        usuario.setValue("Todos");
        FlowPane acoes = new FlowPane(12, 8);
        Map<CheckBox, AcaoAuditada> porCaixa = new LinkedHashMap<>();
        for (AcaoAuditada a : AcaoAuditada.values()) {
            CheckBox cb = new CheckBox(Ui.maiuscula(a.descricao()));
            porCaixa.put(cb, a);
            acoes.getChildren().add(cb);
        }
        javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(acoes);
        rol.setFitToWidth(true);
        rol.setPrefViewportHeight(200);
        HBox periodo = new HBox(8, de, Ui.texto("até", "texto2"), ate);
        periodo.setAlignment(Pos.CENTER_LEFT);
        VBox extra = new VBox(12, Ui.campo("Período", periodo, "Em branco = desde o início / até hoje."),
                Ui.campo("Usuário", usuario, null), Ui.campo("Ações (nenhuma marcada = todas)", rol, null));
        Dialogos.exportar(c, TipoDeRelatorio.AUDITORIA.titulo(), extra, d -> {
            int iu = usuario.getSelectionModel().getSelectedIndex();
            Set<AcaoAuditada> escolhidas = porCaixa.entrySet().stream().filter(e -> e.getKey().isSelected())
                    .map(Map.Entry::getValue).collect(Collectors.toSet());
            FiltroDoRelatorioDeAuditoria f = new FiltroDoRelatorioDeAuditoria(new Periodo(de.getValue(), ate.getValue()),
                    iu <= 0 ? null : usuarios.get(iu - 1).id(), escolhidas);
            return c.s.relatorios().exportarAuditoria(c.sessao, f, d.formato(), d.pasta(), d.separador());
        });
    }

}
