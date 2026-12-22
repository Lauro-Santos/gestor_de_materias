package gestormaterias.apresentacao;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.backup.ServicoDeBackup;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico;
import gestormaterias.aplicacao.externa.ServicoDeCopiaExterna;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.backup.PoliticaDeBackup;
import gestormaterias.dominio.backup.RegistroDeBackup;
import gestormaterias.dominio.backup.TipoDeBackup;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.externa.SituacaoDaCopia;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.instituicao.CampoDoSelo;
import gestormaterias.dominio.instituicao.Cnpj;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.selo.LogoDoSelo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * Administração (administrador e suporte): usuários, Dados da Câmara (com fuso e acerto do
 * relógio), backup e restauração, pasta externa, auditoria, configurações da pesquisa e o
 * diagnóstico técnico (só suporte).
 */
final class TelaAdministracao {

    private final Contexto c;
    private final boolean suporte;
    private final Map<String, VBox> paineis = new LinkedHashMap<>();
    private final Map<String, Runnable> carregar = new LinkedHashMap<>();
    /** Aviso de resultado a mostrar no alto do painel quando ele terminar de recarregar. */
    private final Map<String, Node> aMostrar = new LinkedHashMap<>();

    TelaAdministracao(Contexto c) {
        this.c = c;
        this.suporte = c.sessao.papel() == Papel.SUPORTE;
    }

    Node raiz() {
        VBox raiz = new VBox(18);
        raiz.setPadding(new Insets(28, 32, 28, 32));
        raiz.getChildren().add(Ui.titulo("Administração"));
        if (!c.sessao.papel().gestor()) {
            raiz.getChildren().add(Ui.aviso(Ui.Nivel.INFO, "Só administrador e suporte.", "Sua conta não tem acesso à "
                    + "administração."));
            return raiz;
        }
        secao("Usuários", this::usuarios);
        secao("Dados da Câmara", this::dadosDaCamara);
        secao("Backup", this::backup);
        secao("Pasta externa", this::pastaExterna);
        secao("Auditoria", this::auditoria);
        secao("Pesquisa e alertas", this::pesquisa);
        if (suporte) {
            secao("Diagnóstico", this::diagnostico);
        }
        TabPane abas = new TabPane();
        abas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        paineis.forEach((nome, painel) -> {
            Tab t = new Tab(nome, painel);
            t.setId("aba-" + nome);
            abas.getTabs().add(t);
        });
        abas.getSelectionModel().selectedItemProperty().addListener((o, a, n) -> {
            if (n != null) {
                carregar.get(n.getText()).run();
            }
        });
        carregar.get("Usuários").run();
        raiz.getChildren().add(abas);
        return raiz;
    }

    private void secao(String nome, Runnable acao) {
        VBox v = new VBox(14);
        v.setPadding(new Insets(16, 0, 0, 0));
        paineis.put(nome, v);
        carregar.put(nome, acao);
    }

    private VBox painel(String nome) {
        return paineis.get(nome);
    }

    /** Carrega em segundo plano e mostra; em erro, mostra o aviso no próprio painel. */
    private <T> void montar(String painel, Supplier<T> ler, Function<T, List<Node>> mostrar) {
        VBox p = painel(painel);
        if (p.getChildren().isEmpty()) {
            p.getChildren().setAll(Aplicativo.carregando("Carregando…"));
        }
        Ui.emSegundoPlano(ler::get, r -> {
            p.getChildren().setAll(mostrar.apply(r));
            Node aviso = aMostrar.remove(painel);
            if (aviso != null) {
                p.getChildren().add(0, aviso);
            }
        }, e -> p.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }

    private void erro(String painel, Throwable e) {
        VBox p = painel(painel);
        p.getChildren().removeIf(n -> n.getStyleClass().contains("erro-do-painel"));
        HBox a = Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e));
        a.getStyleClass().add("erro-do-painel");
        p.getChildren().add(0, a);
    }

    private void ok(String painel, String titulo, String texto) {
        VBox p = painel(painel);
        p.getChildren().removeIf(n -> n.getStyleClass().contains("erro-do-painel"));
        HBox a = Ui.aviso(Ui.Nivel.OK, titulo, texto);
        a.getStyleClass().add("erro-do-painel");
        p.getChildren().add(0, a);
    }

    /** Roda uma ação em segundo plano e recarrega o painel; com mensagem de sucesso opcional. */
    private <T> void fazer(String painel, java.util.concurrent.Callable<T> acao, Function<T, String> mensagem) {
        Ui.emSegundoPlano(acao, r -> {
            if (mensagem != null) {
                depois(painel, Ui.Nivel.OK, mensagem.apply(r), null);
            }
            carregar.get(painel).run();
        }, e -> erro(painel, e));
    }

    /** Recarrega o painel e mostra o aviso no alto quando terminar. */
    private void depois(String painel, Ui.Nivel nivel, String titulo, String texto) {
        HBox a = Ui.aviso(nivel, titulo, texto);
        a.getStyleClass().add("erro-do-painel");
        aMostrar.put(painel, a);
    }

    private static <T> TableColumn<T, String> col(String nome, double largura, Function<T, String> f) {
        TableColumn<T, String> col = new TableColumn<>(nome);
        col.setPrefWidth(largura);
        col.setCellValueFactory(v -> new ReadOnlyStringWrapper(f.apply(v.getValue())));
        return col;
    }

    private static GridPane grade() {
        GridPane g = new GridPane();
        g.setHgap(20);
        g.setVgap(8);
        return g;
    }

    private static HBox linha(Node... nos) {
        HBox h = new HBox(10, nos);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    // ================================================================== usuários

    private void usuarios() {
        montar("Usuários", () -> c.s.identidade().listar(c.sessao), lista -> {
            TableView<Usuario> t = new TableView<>();
            t.getColumns().add(col("Login", 140, Usuario::login));
            t.getColumns().add(col("Nome", 230, Usuario::nome));
            t.getColumns().add(col("Papel", 140, u -> Ui.maiuscula(u.papel().descricao())));
            t.getColumns().add(col("Permissões", 300, u -> u.papel() != Papel.OPERADOR ? "todas do papel"
                    : u.permissoes().isEmpty() ? "nenhuma" : u.permissoes().stream().map(Permissao::descricao)
                            .collect(Collectors.joining("; "))));
            TableColumn<Usuario, Usuario> sit = new TableColumn<>("Situação");
            sit.setPrefWidth(190);
            sit.setCellValueFactory(v -> new ReadOnlyObjectWrapper<>(v.getValue()));
            sit.setCellFactory(x -> new TableCell<>() {
                @Override
                protected void updateItem(Usuario u, boolean vazio) {
                    super.updateItem(u, vazio);
                    if (vazio || u == null) {
                        setGraphic(null);
                        return;
                    }
                    FlowPane f = new FlowPane(4, 4);
                    if (!u.ativo()) {
                        f.getChildren().add(Ui.pilula("Inativo", "atencao"));
                    } else if (u.bloqueado(Instant.now())) {
                        f.getChildren().add(Ui.pilula("Bloqueado até " + c.diaHora(u.bloqueadoAte().orElseThrow()), "erro"));
                    } else {
                        f.getChildren().add(Ui.pilula("Ativo", "ok"));
                    }
                    if (u.trocarSenha()) {
                        f.getChildren().add(Ui.pilula("Senha temporária", "info"));
                    }
                    setGraphic(f);
                }
            });
            t.getColumns().add(sit);
            t.getItems().setAll(lista);
            t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            t.setPrefHeight(Math.max(220, 48 + 44 * lista.size()));
            var sel = t.getSelectionModel().selectedItemProperty();
            Button criar = Ui.primario("Criar usuário", () -> editarUsuario(null));
            Button alterar = Ui.botao("Alterar", () -> editarUsuario(sel.get()), "leve");
            Button ativar = Ui.botao("Ativar ou desativar", () -> fazer("Usuários",
                    () -> c.s.identidade().ativar(c.sessao, sel.get().id(), !sel.get().ativo()),
                    u -> (u.ativo() ? "Ativado: " : "Desativado: ") + u.login()), "leve");
            Button senha = Ui.botao("Redefinir senha…", () -> redefinirSenha(sel.get()), "leve");
            Button desbloquear = Ui.botao("Desbloquear", () -> fazer("Usuários",
                    () -> c.s.identidade().desbloquear(c.sessao, sel.get().id()), u -> "Desbloqueado: " + u.login()),
                    "leve");
            Button historico = Ui.botao("Histórico", () -> {
                Usuario u = sel.get();
                Ui.emSegundoPlano(() -> c.s.auditoria().listar(c.sessao, FiltroDeAuditoria.doUsuario(u.id())),
                        ev -> {
                            javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(
                                    TelaMaterias.auditoria(c, ev));
                            rol.setFitToWidth(true);
                            rol.setPrefViewportHeight(460);
                            Dialogos.confirmar(c, "Ações de " + u.login() + " (mais recentes primeiro)", rol, "Fechar");
                        }, e -> erro("Usuários", e));
            }, "leve");
            for (Button b : new Button[] {alterar, ativar, senha, desbloquear, historico}) {
                b.disableProperty().bind(sel.isNull());
            }
            Button codigo = Ui.botao("Código de recuperação…", this::codigoDeRecuperacao, "leve");
            List<Node> nos = new ArrayList<>();
            nos.add(new FlowPane(8, 8, criar, alterar, ativar, senha, desbloquear, historico, codigo));
            nos.add(t);
            nos.add(Ui.texto("Operador tem só as permissões marcadas; administrador e suporte têm todas. Quem recebe "
                    + "senha temporária troca no primeiro acesso.", "dica"));
            return nos;
        });
    }

    private void editarUsuario(Usuario atual) {
        TextField login = new TextField(atual == null ? "" : atual.login());
        login.setDisable(atual != null);
        TextField nome = new TextField(atual == null ? "" : atual.nome());
        ToggleGroup g = new ToggleGroup();
        Map<Papel, RadioButton> papeis = new EnumMap<>(Papel.class);
        VBox caixaPapeis = new VBox(6);
        for (Papel p : new Papel[] {Papel.OPERADOR, Papel.ADMINISTRADOR, Papel.SUPORTE}) {
            if (p == Papel.SUPORTE && !suporte) {
                continue; // só o suporte cria ou promove suporte
            }
            RadioButton r = new RadioButton(Ui.maiuscula(p.descricao()) + switch (p) {
                case OPERADOR -> " — só o que for marcado abaixo";
                case ADMINISTRADOR -> " — tudo, inclusive usuários e Dados da Câmara";
                case SUPORTE -> " — tudo e o diagnóstico técnico";
            });
            r.setToggleGroup(g);
            papeis.put(p, r);
            caixaPapeis.getChildren().add(r);
        }
        RadioButton inicial = papeis.get(atual == null ? Papel.OPERADOR : atual.papel());
        if (inicial != null) {
            inicial.setSelected(true);
        }
        Map<Permissao, CheckBox> perms = new EnumMap<>(Permissao.class);
        VBox caixaPerms = new VBox(6);
        for (Permissao p : Permissao.values()) {
            CheckBox cb = new CheckBox(Ui.maiuscula(p.descricao()));
            cb.setSelected(atual == null ? p == Permissao.PROTOCOLAR || p == Permissao.CONSULTAR
                    : atual.permissoes().contains(p));
            perms.put(p, cb);
            caixaPerms.getChildren().add(cb);
        }
        RadioButton operador = papeis.get(Papel.OPERADOR);
        caixaPerms.disableProperty().bind(operador.selectedProperty().not());
        PasswordField senha = new PasswordField();
        VBox corpo = new VBox(12, Ui.campo("Login", login, atual == null ? "De " + Usuario.MIN_LOGIN + " a "
                + Usuario.MAX_LOGIN + " caracteres; não muda depois." : "O login não muda."),
                Ui.campo("Nome completo", nome, null), Ui.campo("Papel", caixaPapeis, null),
                Ui.campo("Permissões do operador", caixaPerms, null));
        if (atual == null) {
            corpo.getChildren().add(Ui.campo("Senha temporária", senha, "A pessoa troca no primeiro acesso."));
        }
        javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(corpo);
        rol.setFitToWidth(true);
        rol.setPrefViewportHeight(520);
        Dialogos.formulario(c, atual == null ? "Criar usuário" : "Alterar " + atual.login(), rol, "Salvar", () -> {
            Papel papel = papeis.entrySet().stream().filter(e -> e.getValue().isSelected()).map(Map.Entry::getKey)
                    .findFirst().orElse(Papel.OPERADOR);
            Set<Permissao> escolhidas = papel != Papel.OPERADOR ? Set.of() : perms.entrySet().stream()
                    .filter(e -> e.getValue().isSelected()).map(Map.Entry::getKey)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Permissao.class)));
            return atual == null ? c.s.identidade().criar(c.sessao, login.getText().strip(), nome.getText(), papel,
                    escolhidas, senha.getText()) : c.s.identidade().alterar(c.sessao, atual.id(), nome.getText(), papel,
                            escolhidas);
        }).ifPresent(u -> {
            depois("Usuários", Ui.Nivel.OK, (atual == null ? "Criado: " : "Alterado: ") + u.login(), null);
            carregar.get("Usuários").run();
        });
    }

    private void redefinirSenha(Usuario u) {
        PasswordField nova = new PasswordField();
        Node explicacao = new VBox(12, Ui.texto(u.login() + " vai trocá-la no próximo acesso.", "texto2"),
                Ui.campo("Senha temporária para " + u.login(), nova, null));
        Dialogos.comSenha(c, "Redefinir a senha de " + u.login(), explicacao, "Redefinir", minha -> {
            c.s.identidade().redefinirSenha(c.sessao, minha, u.id(), nova.getText());
            return Boolean.TRUE;
        }).ifPresent(x -> ok("Usuários", "Senha redefinida.", u.login() + " vai trocá-la no próximo acesso."));
    }

    private void codigoDeRecuperacao() {
        ToggleGroup g = new ToggleGroup();
        RadioButton camara = new RadioButton("Da Câmara — recupera a conta de um administrador");
        RadioButton doSuporte = new RadioButton("Do suporte — recupera uma conta de suporte");
        camara.setToggleGroup(g);
        doSuporte.setToggleGroup(g);
        camara.setSelected(true);
        VBox escolha = new VBox(6, camara);
        if (suporte) {
            escolha.getChildren().add(doSuporte);
        }
        Node explicacao = new VBox(12, Ui.texto("O código permite definir uma senha nova sem saber a atual, na tela de "
                + "entrada (\"Esqueci a senha\"). Vale uma única vez; um código novo substitui o anterior.", "texto2"),
                escolha);
        Dialogos.comSenha(c, "Gerar código de recuperação", explicacao, "Gerar", senha -> c.s.identidade()
                .gerarCodigoDeRecuperacao(c.sessao, senha, doSuporte.isSelected() ? CodigoDeRecuperacao.Tipo.SUPORTE
                        : CodigoDeRecuperacao.Tipo.CAMARA)).ifPresent(codigo -> {
                            TextField mostrado = new TextField(codigo);
                            mostrado.setEditable(false);
                            mostrado.getStyleClass().add("mono");
                            mostrado.setAccessibleText("Código de recuperação");
                            Dialogos.confirmar(c, "Anote o código agora", new VBox(12, mostrado, Ui.aviso(Ui.Nivel.ATENCAO,
                                    "Ele não será mostrado de novo.", "Anote ou imprima e guarde em lugar seguro, longe "
                                            + "do computador. Quem tiver o código consegue trocar a senha.")), "Anotei");
                        });
    }

    // ================================================================== Dados da Câmara

    private record Camara(Optional<RegistroInstitucional> vigente, ZoneId emUso, ZoneId configurado) {
    }

    private void dadosDaCamara() {
        montar("Dados da Câmara", () -> new Camara(c.s.instituicao().vigente(c.sessao), c.s.instituicao().fusoEmUso(),
                c.s.instituicao().fusoConfigurado(c.sessao)), d -> {
                    List<Node> nos = new ArrayList<>();
                    nos.add(Ui.texto("Valem para os próximos protocolos. Matérias já protocoladas, mesmo corrigidas, "
                            + "mantêm os dados da época.", "texto2"));
                    GridPane g = grade();
                    if (d.vigente().isEmpty()) {
                        nos.add(Ui.aviso(Ui.Nivel.ATENCAO, "Ainda não preenchidos.", "O selo e o comprovante saem sem "
                                + "o nome da instituição."));
                    } else {
                        int[] i = {0};
                        d.vigente().get().dados().descrever().forEach((k, v) -> TelaMaterias.linha(g, i[0]++,
                                Ui.maiuscula(k), v));
                        TelaMaterias.linha(g, i[0], "Em vigor desde", c.dataHora(d.vigente().get().vigenteDesde()));
                    }
                    Button alterar = Ui.primario(d.vigente().isEmpty() ? "Preencher" : "Alterar",
                            () -> editarCamara(d.vigente().map(RegistroInstitucional::dados).orElse(null)));
                    Button historico = Ui.botao("Histórico", this::historicoDaCamara, "leve");
                    nos.add(Ui.cartao(g, linha(alterar, historico)));

                    GridPane rel = grade();
                    TelaMaterias.linha(rel, 0, "Fuso horário", d.emUso().getId() + " — "
                            + CalendarioInstitucional.FUSOS_DO_BRASIL.getOrDefault(d.emUso().getId(), "")
                            + (d.configurado().equals(d.emUso()) ? "" : " (passa a " + d.configurado().getId()
                                    + " na próxima abertura)"));
                    TelaMaterias.linha(rel, 1, "Hora deste computador", c.dataHora(Instant.now()));
                    VBox cartao = Ui.cartao(Ui.texto("Relógio", "subtitulo"), rel);
                    if (suporte) {
                        cartao.getChildren().add(linha(Ui.botao("Fuso horário…", () -> fuso(d.configurado()), "leve"),
                                Ui.botao("Registrar acerto do relógio…", this::acertoDoRelogio, "leve")));
                    } else {
                        cartao.getChildren().add(Ui.texto("O fuso e o acerto do relógio são feitos pelo suporte.", "dica"));
                    }
                    nos.add(cartao);
                    return nos;
                });
    }

    private void editarCamara(DadosInstitucionais a) {
        TextField nome = new TextField(a == null ? "" : a.nome());
        TextField depto = new TextField(a == null || a.departamento() == null ? "" : a.departamento());
        TextField municipio = new TextField(a == null || a.municipio() == null ? "" : a.municipio());
        ComboBox<String> uf = new ComboBox<>();
        uf.getItems().add("");
        uf.getItems().addAll(DadosInstitucionais.UFS.stream().sorted().toList());
        uf.setValue(a == null || a.uf() == null ? "" : a.uf());
        uf.setAccessibleText("UF");
        TextField cnpj = new TextField(a == null || a.cnpj() == null ? "" : a.cnpj());
        TextField livre = new TextField(a == null || a.textoLivre() == null ? "" : a.textoLivre());
        Set<CampoDoSelo> atuais = a == null ? EnumSet.of(CampoDoSelo.INSTITUICAO) : a.noSelo();
        Map<CampoDoSelo, CheckBox> campos = new EnumMap<>(CampoDoSelo.class);
        FlowPane caixas = new FlowPane(14, 8);
        for (CampoDoSelo cs : CampoDoSelo.values()) {
            CheckBox cb = new CheckBox(Ui.maiuscula(cs.descricao()));
            cb.setSelected(atuais.contains(cs));
            campos.put(cs, cb);
            caixas.getChildren().add(cb);
        }
        // logo
        LogoDoSelo[] logo = {a == null ? null : a.logo()};
        String[] svgNovo = {null};
        Label logoAtual = Ui.texto(logo[0] == null ? "Nenhuma" : logo[0].descricao(), "dica");
        ComboBox<LogoDoSelo.Cor> cor = new ComboBox<>();
        cor.getItems().setAll(LogoDoSelo.Cor.values());
        cor.setConverter(TelaMaterias.conversor(LogoDoSelo.Cor::descricao));
        cor.setValue(logo[0] == null ? LogoDoSelo.Cor.CINZA_CLARO : logo[0].cor());
        ComboBox<LogoDoSelo.Lado> lado = new ComboBox<>();
        lado.getItems().setAll(LogoDoSelo.Lado.values());
        lado.setConverter(TelaMaterias.conversor(LogoDoSelo.Lado::descricao));
        lado.setValue(logo[0] == null ? LogoDoSelo.Lado.ESQUERDA : logo[0].lado());
        Spinner<Integer> tamanho = new Spinner<>(LogoDoSelo.MIN_TAMANHO, LogoDoSelo.MAX_TAMANHO,
                logo[0] == null ? LogoDoSelo.MAX_TAMANHO : logo[0].tamanho(), 5);
        tamanho.setEditable(true);
        tamanho.setPrefWidth(90);
        HBox ajustes = linha(new Label("Cor"), cor, new Label("Lado"), lado, new Label("Altura (%)"), tamanho);
        ajustes.setDisable(logo[0] == null);
        boolean[] retirar = {false};
        Button escolherLogo = Ui.botao("Escolher SVG…", () -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Logo vetorial (SVG)", "*.svg", "*.SVG"));
            java.io.File f = fc.showOpenDialog(c.palco);
            if (f == null) {
                return;
            }
            try {
                if (Files.size(f.toPath()) > LogoDoSelo.MAX_BYTES) {
                    throw new gestormaterias.dominio.ErroDeDominio("o SVG passa de " + LogoDoSelo.MAX_BYTES / 1024
                            + " KB; simplifique-o no editor");
                }
                String svg = Files.readString(f.toPath(), StandardCharsets.UTF_8);
                svgNovo[0] = svg.startsWith("\uFEFF") ? svg.substring(1) : svg;
                gestormaterias.dominio.selo.LeitorDeSvg.ler(svgNovo[0]);
                retirar[0] = false;
                logoAtual.setText("Nova: " + f.getName());
                ajustes.setDisable(false);
            } catch (java.io.IOException | RuntimeException e) {
                svgNovo[0] = null;
                logoAtual.setText("Logo recusada: " + c.falha(e));
            }
        }, "leve");
        Button retirarLogo = Ui.botao("Retirar a logo", () -> {
            retirar[0] = true;
            svgNovo[0] = null;
            logoAtual.setText("Será retirada");
            ajustes.setDisable(true);
        }, "leve");
        VBox corpo = new VBox(12,
                Ui.campo("Nome da instituição", nome, "Ex.: Câmara Municipal de Exemplo"),
                Ui.campo("Departamento (opcional)", depto, "Ex.: Secretaria Legislativa"),
                Ui.campo("Município e UF (opcionais)", linha(municipio, uf), null),
                Ui.campo("CNPJ (opcional)", cnpj, null),
                Ui.campo("Texto livre do selo (opcional)", livre, "Até " + DadosInstitucionais.MAX_TEXTO_LIVRE
                        + " caracteres."),
                Ui.campo("Campos opcionais no selo Institucional", caixas, "Os dados essenciais do protocolo sempre "
                        + "aparecem."),
                Ui.campo("Logo no selo (modelos Institucional e Minimalista)", new VBox(8, logoAtual,
                        linha(escolherLogo, retirarLogo), ajustes), "SVG vetorial, recolorido numa cor só."));
        javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(corpo);
        rol.setFitToWidth(true);
        rol.setPrefViewportHeight(540);
        Dialogos.formulario(c, "Dados da Câmara", rol, "Salvar", () -> {
            String cnpjValido = cnpj.getText().isBlank() ? null : Cnpj.validar(cnpj.getText());
            String m = vazio(municipio);
            String d = vazio(depto);
            String l = vazio(livre);
            Set<CampoDoSelo> escolha = campos.entrySet().stream().filter(e -> e.getValue().isSelected())
                    .map(Map.Entry::getKey).collect(Collectors.toCollection(() -> EnumSet.noneOf(CampoDoSelo.class)));
            escolha.removeIf(cs -> switch (cs) { // campo vazio sai do selo, em vez de dar erro
                case INSTITUICAO -> false;
                case DEPARTAMENTO -> d == null;
                case MUNICIPIO -> m == null;
                case CNPJ -> cnpjValido == null;
                case TEXTO_LIVRE -> l == null;
            });
            LogoDoSelo novaLogo;
            if (retirar[0]) {
                novaLogo = null;
            } else if (svgNovo[0] != null) {
                novaLogo = new LogoDoSelo(svgNovo[0], cor.getValue(), lado.getValue(), tamanho.getValue());
            } else {
                novaLogo = logo[0] == null ? null : logo[0].com(cor.getValue(), lado.getValue(), tamanho.getValue());
            }
            c.s.instituicao().alterar(c.sessao, new DadosInstitucionais(nome.getText().strip(), d, m,
                    m == null ? null : uf.getValue().isEmpty() ? null : uf.getValue(), cnpjValido, l, escolha, novaLogo));
            return Boolean.TRUE;
        }).ifPresent(x -> {
            depois("Dados da Câmara", Ui.Nivel.OK, "Dados gravados.", "Valem a partir do próximo protocolo e das "
                    + "prévias.");
            carregar.get("Dados da Câmara").run();
            c.atualizarNomeDaCamara.run();
        });
    }

    private static String vazio(TextField t) {
        return t.getText().isBlank() ? null : t.getText().strip();
    }

    private void historicoDaCamara() {
        Ui.emSegundoPlano(() -> c.s.instituicao().historico(c.sessao), h -> {
            VBox v = new VBox(12);
            if (h.isEmpty()) {
                v.getChildren().add(Ui.texto("Nenhuma alteração registrada.", "dica"));
            }
            for (RegistroInstitucional reg : h) {
                GridPane g = grade();
                int[] i = {0};
                reg.dados().descrever().forEach((k, val) -> TelaMaterias.linha(g, i[0]++, Ui.maiuscula(k), val));
                v.getChildren().add(Ui.cartao(Ui.texto("Desde " + c.dataHora(reg.vigenteDesde()), "rotulo"), g));
            }
            javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(v);
            rol.setFitToWidth(true);
            rol.setPrefViewportHeight(480);
            Dialogos.confirmar(c, "Histórico dos Dados da Câmara", rol, "Fechar");
        }, e -> erro("Dados da Câmara", e));
    }

    private void fuso(ZoneId atual) {
        ComboBox<String> f = new ComboBox<>();
        f.getItems().setAll(CalendarioInstitucional.FUSOS_DO_BRASIL.keySet());
        f.setConverter(TelaMaterias.conversor(id -> id + " — " + CalendarioInstitucional.FUSOS_DO_BRASIL.get(id)));
        f.setValue(atual.getId());
        Dialogos.formulario(c, "Fuso horário da Câmara", Ui.campo("Fuso", f, "Vale a partir da próxima abertura do "
                + "Protocola."), "Salvar", () -> {
                    c.s.instituicao().configurarFuso(c.sessao, f.getValue());
                    return Boolean.TRUE;
                }).ifPresent(x -> carregar.get("Dados da Câmara").run());
    }

    private void acertoDoRelogio() {
        javafx.scene.control.TextArea motivo = new javafx.scene.control.TextArea();
        motivo.setPrefRowCount(2);
        motivo.setWrapText(true);
        Node explicacao = new VBox(12, Ui.texto("Use só se o relógio do computador esteve adiantado e já foi acertado: "
                + "os registros gravados com a data adiantada deixam de bloquear o protocolo. Hora do computador agora: "
                + c.dataHora(Instant.now()) + ".", "texto2"), Ui.campo("Motivo (obrigatório)", motivo, null));
        Dialogos.comSenha(c, "Registrar acerto do relógio", explicacao, "Registrar", senha -> {
            c.s.materias().reconhecerAcertoDoRelogio(c.sessao, senha, motivo.getText());
            return Boolean.TRUE;
        }).ifPresent(x -> ok("Dados da Câmara", "Acerto do relógio registrado na auditoria.", null));
    }

    // ================================================================== backup

    private record Backup(ServicoDeBackup.Situacao situacao, boolean agendada) {
    }

    private void backup() {
        montar("Backup", () -> new Backup(c.s.backup().situacao(c.sessao), c.s.backup().restauracaoAgendada()), b -> {
            ServicoDeBackup.Situacao st = b.situacao();
            List<Node> nos = new ArrayList<>();
            st.alertas().forEach(a -> nos.add(Ui.aviso(Ui.Nivel.ATENCAO, Ui.maiuscula(a) + ".", null)));
            if (b.agendada()) {
                nos.add(Ui.aviso(Ui.Nivel.INFO, "Há uma restauração agendada.", "Ela é aplicada na próxima abertura."));
            }
            GridPane g = grade();
            TelaMaterias.linha(g, 0, "Pasta de backup", st.pasta().map(Path::toString).orElse("não configurada"));
            TelaMaterias.linha(g, 1, "Senha do backup", st.senhaDefinidaEm().map(i -> "definida em " + c.dataHora(i))
                    .orElse("NÃO DEFINIDA — nenhum backup é feito sem ela"));
            TelaMaterias.linha(g, 2, "Último backup", st.ultimoConcluido().map(r -> c.dataHora(r.concluidoEm()) + " ("
                    + r.tipo().descricao() + ", " + ServicoDeBackup.tamanho(r.tamanho()) + ")").orElse("nenhum"));
            int i = 3;
            if (st.ultimoNaPasta().isPresent()) {
                TelaMaterias.linha(g, i++, "Mais recente na pasta", c.dataHora(st.ultimoNaPasta().get()));
            }
            if (st.pasta().isPresent()) {
                TelaMaterias.linha(g, i++, "Automático devido hoje", st.devido().map(TipoDeBackup::descricao)
                        .orElse("nenhum (já feito)"));
            }
            TelaMaterias.linha(g, i, "Regra", Ui.maiuscula(st.politica().descricao()));
            Button pasta = Ui.botao("Escolher a pasta…", () -> {
                Path p = Restauracao.escolherPasta(c, "Pasta de backup (pendrive, HD externo ou outro computador)");
                if (p != null) {
                    fazer("Backup", () -> c.s.backup().configurarPasta(c.sessao, p), mesma -> "Pasta configurada.");
                }
            }, "leve");
            Button senha = Ui.botao(st.senhaDefinidaEm().isPresent() ? "Trocar a senha…" : "Definir a senha…",
                    this::senhaDoBackup, st.senhaDefinidaEm().isPresent() ? "leve" : "primario");
            Button regra = Ui.botao("Mudar a regra…", () -> regraDoBackup(st.politica()), "leve");
            Button agora = Ui.primario("Fazer backup agora…", this::backupAgora);
            agora.setDisable(st.pasta().isEmpty() || st.senhaDefinidaEm().isEmpty());
            nos.add(Ui.cartao(g, linha(agora, pasta, senha, regra)));

            Button verificar = Ui.botao("Verificar todos", () -> Ui.emSegundoPlano(() -> c.s.backup().verificar(c.sessao),
                    v -> {
                        VBox lista = new VBox(6);
                        if (v.isEmpty()) {
                            lista.getChildren().add(Ui.texto("Nenhum backup na pasta.", "dica"));
                        }
                        v.forEach(x -> lista.getChildren().add(Ui.texto((x.integro() ? "OK · " : "PROBLEMA · ")
                                + x.arquivo().getFileName() + (x.integro() ? "" : " — " + x.problema()), "texto2")));
                        Dialogos.confirmar(c, "Verificação dos backups", rolagem(lista), "Fechar");
                    }, e -> erro("Backup", e)), "leve");
            Button listar = Ui.botao("Backups da pasta", () -> Ui.emSegundoPlano(() -> c.s.backup().listar(c.sessao, null),
                    l -> {
                        VBox lista = new VBox(6);
                        List<gestormaterias.aplicacao.portas.CopiasDeSeguranca.BackupEncontrado> bs = new ArrayList<>(
                                l.backups());
                        java.util.Collections.reverse(bs);
                        if (bs.isEmpty()) {
                            lista.getChildren().add(Ui.texto("Nenhum backup encontrado.", "dica"));
                        }
                        bs.forEach(x -> lista.getChildren().add(Ui.texto(c.dataHora(x.manifesto().criadoEm()) + " · "
                                + x.manifesto().tipo().descricao() + " · " + ServicoDeBackup.tamanho(x.tamanhoDoArquivo())
                                + " · " + x.manifesto().documentos().size() + " PDFs · " + x.arquivo().getFileName(),
                                "texto2")));
                        l.ilegiveis().forEach(x -> lista.getChildren().add(Ui.texto("Ilegível: " + x.arquivo()
                                .getFileName() + " — " + x.problema(), "dica")));
                        l.trancados().forEach(x -> lista.getChildren().add(Ui.texto("Protegido por outra senha: "
                                + x.arquivo().getFileName(), "dica")));
                        Dialogos.confirmar(c, "Backups da pasta (mais recentes primeiro)", rolagem(lista), "Fechar");
                    }, e -> erro("Backup", e)), "leve");
            Button historico = Ui.botao("Histórico", () -> Ui.emSegundoPlano(() -> c.s.backup().historico(c.sessao, 30),
                    h -> {
                        VBox lista = new VBox(6);
                        for (RegistroDeBackup r : h) {
                            lista.getChildren().add(Ui.texto(c.dataHora(r.concluidoEm()) + " · " + r.tipo().descricao()
                                    + " · " + (r.concluido() ? "concluído · " + r.arquivo() + " ("
                                            + ServicoDeBackup.tamanho(r.tamanho()) + ", " + r.documentos() + " PDFs)"
                                            : "FALHOU · " + r.mensagem()) + " · " + r.solicitante().orElse("automático"),
                                    "texto2"));
                        }
                        if (h.isEmpty()) {
                            lista.getChildren().add(Ui.texto("Nenhuma execução.", "dica"));
                        }
                        Dialogos.confirmar(c, "Histórico de backups", rolagem(lista), "Fechar");
                    }, e -> erro("Backup", e)), "leve");
            Button preventivas = Ui.botao("Cópias preventivas", () -> Ui.emSegundoPlano(
                    () -> c.s.backup().copiasPreventivas(c.sessao), lista -> {
                        VBox v = new VBox(6);
                        lista.forEach(x -> v.getChildren().add(Ui.texto(c.dataHora(x.feitaEm()) + " · " + x.descricao()
                                + " · " + ServicoDeBackup.tamanho(x.tamanho()) + " · " + x.caminho(), "texto2")));
                        if (lista.isEmpty()) {
                            v.getChildren().add(Ui.texto("Nenhuma cópia preventiva guardada.", "dica"));
                        }
                        v.getChildren().add(Ui.texto("São feitas antes de atualizar e de restaurar; ficam "
                                + ServicoDeBackup.DIAS_DAS_COPIAS_PREVENTIVAS + " dias.", "dica"));
                        Dialogos.confirmar(c, "Cópias preventivas do banco", rolagem(v), "Fechar");
                    }, e -> erro("Backup", e)), "leve");
            Button desbloquear = Ui.botao("Abrir backups de outra senha…", () -> {
                Path p = Restauracao.escolherPasta(c, "Pasta dos backups (cancele para usar a configurada)");
                PasswordField s = new PasswordField();
                Dialogos.formulario(c, "Abrir backups de outra senha", Ui.campo("Senha do backup", s, "A chave fica "
                        + "guardada neste computador."), "Abrir", () -> c.s.backup().desbloquear(c.sessao, p, s.getText()))
                        .ifPresent(n -> ok("Backup", n + " backup(s) aberto(s).", null));
            }, "leve");
            Button restaurar = Ui.botao("Restaurar um backup…", () -> Restauracao.naAdministracao(c,
                    st.pasta().orElse(null)), "leve", "perigo-texto");
            FlowPane outras = new FlowPane(10, 8, verificar, listar, historico, preventivas, desbloquear, restaurar);
            for (Node n : outras.getChildren()) {
                ((Button) n).setMinWidth(Button.USE_PREF_SIZE);
            }
            if (b.agendada()) {
                outras.getChildren().add(Ui.botao("Cancelar a restauração agendada", () -> fazer("Backup", () -> {
                    c.s.backup().cancelarRestauracao(c.sessao);
                    return Boolean.TRUE;
                }, x -> "Restauração cancelada."), "leve"));
            }
            nos.add(Ui.cartao(Ui.texto("Conferência e restauração", "subtitulo"), outras,
                    Ui.texto("Os backups também são verificados sozinhos a cada " + ServicoDeBackup.DIAS_ENTRE_VERIFICACOES
                            + " dias.", "dica")));
            return nos;
        });
    }

    private static Node rolagem(Node n) {
        javafx.scene.control.ScrollPane rol = new javafx.scene.control.ScrollPane(n);
        rol.setFitToWidth(true);
        rol.setPrefViewportHeight(440);
        return rol;
    }

    private void senhaDoBackup() {
        PasswordField nova = new PasswordField();
        PasswordField repetida = new PasswordField();
        Node explicacao = new VBox(12, Ui.aviso(Ui.Nivel.ATENCAO, "Escreva a senha em papel e guarde longe do computador.",
                "Se o computador for perdido e ninguém souber a senha, os backups não abrem: não há recuperação. Use "
                        + "pelo menos " + ServicoDeBackup.MINIMO_DA_SENHA + " caracteres; uma frase longa é mais fácil "
                        + "de lembrar."), Ui.campo("Nova senha do backup", nova, null),
                Ui.campo("Repita a senha do backup", repetida, null));
        Dialogos.comSenha(c, "Senha do backup", explicacao, "Definir", minha -> {
            c.s.backup().definirSenhaDoBackup(c.sessao, minha, nova.getText(), repetida.getText());
            return Boolean.TRUE;
        }).ifPresent(x -> {
            depois("Backup", Ui.Nivel.OK, "Senha do backup definida.", "Os próximos backups são cifrados com ela "
                    + "(depois de uma troca, o próximo é completo).");
            carregar.get("Backup").run();
        });
    }

    private void regraDoBackup(PoliticaDeBackup atual) {
        Spinner<Integer> completos = new Spinner<>(1, PoliticaDeBackup.MAXIMO_ENTRE_COMPLETOS, atual.diasEntreCompletos());
        Spinner<Integer> dias = new Spinner<>(PoliticaDeBackup.MINIMO_DE_DIAS, PoliticaDeBackup.MAXIMO_DE_DIAS,
                atual.diasDeRetencao());
        Spinner<Integer> meses = new Spinner<>(0, PoliticaDeBackup.MAXIMO_DE_MESES, atual.mesesDeRetencao());
        for (Spinner<Integer> s : List.of(completos, dias, meses)) {
            s.setEditable(true);
            s.setPrefWidth(110);
        }
        VBox corpo = new VBox(12, Ui.texto("Padrão aprovado: " + PoliticaDeBackup.PADRAO.descricao() + ".", "dica"),
                Ui.campo("Dias entre backups completos", completos, "1 = completo todo dia; nos outros, incremental."),
                Ui.campo("Guardar todos os backups dos últimos (dias)", dias, null),
                Ui.campo("Guardar o último completo de cada mês por (meses)", meses, "0 = não guardar."));
        Optional<PoliticaDeBackup> nova = Dialogos.formulario(c, "Regra do backup", corpo, "Continuar",
                () -> new PoliticaDeBackup(completos.getValue(), dias.getValue(), meses.getValue()));
        if (nova.isEmpty()) {
            return;
        }
        Ui.emSegundoPlano(() -> c.s.backup().previaDaRetencao(c.sessao, nova.get()), apagaria -> {
            Node corpo2 = apagaria.isEmpty() ? Ui.texto("Com ela, nenhum backup da pasta seria apagado agora.", "texto2")
                    : new VBox(8, Ui.aviso(Ui.Nivel.ATENCAO, apagaria.size() + " backup(s) da pasta serão apagados "
                            + "depois do próximo backup.", apagaria.stream().map(p -> p.getFileName().toString())
                                    .collect(Collectors.joining(", "))));
            Dialogos.formulario(c, "Nova regra: " + nova.get().descricao(), corpo2, "Salvar a regra", () -> {
                c.s.backup().configurarPolitica(c.sessao, nova.get());
                return Boolean.TRUE;
            }).ifPresent(x -> carregar.get("Backup").run());
        }, e -> erro("Backup", e));
    }

    private void backupAgora() {
        ToggleGroup g = new ToggleGroup();
        RadioButton incremental = new RadioButton("Incremental — só o que mudou desde o último completo");
        RadioButton completo = new RadioButton("Completo — tudo");
        incremental.setToggleGroup(g);
        completo.setToggleGroup(g);
        incremental.setSelected(true);
        if (!Dialogos.confirmar(c, "Fazer backup agora", new VBox(8, incremental, completo), "Fazer o backup")) {
            return;
        }
        TipoDeBackup tipo = completo.isSelected() ? TipoDeBackup.COMPLETO : TipoDeBackup.INCREMENTAL;
        painel("Backup").getChildren().add(0, Aplicativo.carregando("Fazendo o backup…"));
        Ui.emSegundoPlano(() -> c.s.backup().executarAgora(c.sessao, tipo), r -> {
            // o aviso de mesmo disco já aparece na situação do backup; os demais vão junto
            List<String> avisos = r.avisos().stream().filter(a -> !a.contains("mesma unidade")).toList();
            depois("Backup", avisos.isEmpty() ? Ui.Nivel.OK : Ui.Nivel.ATENCAO, "Backup "
                    + r.manifesto().tipo().descricao() + " gravado e conferido.", r.arquivo() + " · "
                    + ServicoDeBackup.tamanho(r.tamanho()) + (r.removidos().isEmpty() ? "" : " · retenção: "
                            + r.removidos().size() + " backup(s) antigo(s) apagado(s)")
                    + avisos.stream().map(a -> "\nAtenção: " + a).collect(Collectors.joining()));
            carregar.get("Backup").run();
        }, e -> {
            depois("Backup", Ui.Nivel.ERRO, null, c.falha(e));
            carregar.get("Backup").run();
        });
    }

    // ================================================================== pasta externa

    private record Externa(Optional<Path> pasta, List<SituacaoDaCopia> problemas, Map<String, String> nomes) {
    }

    private void pastaExterna() {
        montar("Pasta externa", () -> {
            Optional<Path> p = c.s.copiaExterna().pasta(c.sessao);
            List<SituacaoDaCopia> probs = p.isEmpty() ? List.of() : c.s.copiaExterna().comProblema(c.sessao);
            Map<String, String> nomes = new LinkedHashMap<>();
            for (SituacaoDaCopia s : probs) {
                nomes.put(s.materiaId(), c.s.materias().buscar(c.sessao, s.materiaId()).map(m -> m.vigente()
                        .identificacao() + (m.estado() == EstadoMateria.CANCELADA ? " (cancelada)" : ""))
                        .orElse(s.materiaId()));
            }
            return new Externa(p, probs, nomes);
        }, x -> {
            List<Node> nos = new ArrayList<>();
            nos.add(Ui.texto("Só a versão vigente de cada matéria vai para a pasta; o Protocola nunca sobrescreve nem "
                    + "apaga arquivo que não gravou.", "texto2"));
            GridPane g = grade();
            TelaMaterias.linha(g, 0, "Pasta", x.pasta().map(Path::toString).orElse("não configurada — nenhuma cópia é "
                    + "gravada até ser escolhida"));
            Button escolher = Ui.primario("Escolher a pasta…", () -> {
                Path p = Restauracao.escolherPasta(c, "Pasta externa (rede ou outro disco)");
                if (p != null) {
                    fazer("Pasta externa", () -> c.s.copiaExterna().configurarPasta(c.sessao, p),
                            r -> "Pasta configurada. Em dia: " + r.emDia() + "; precisam de atenção: "
                                    + r.comProblema().size() + ".");
                }
            });
            Button verificar = Ui.botao("Verificar a pasta", () -> fazer("Pasta externa",
                    () -> c.s.copiaExterna().verificar(c.sessao), r -> "Verificação concluída. Em dia: " + r.emDia()
                            + "; precisam de atenção: " + r.comProblema().size() + "."), "leve");
            verificar.setDisable(x.pasta().isEmpty());
            nos.add(Ui.cartao(g, linha(escolher, verificar)));
            if (x.pasta().isPresent()) {
                if (x.problemas().isEmpty()) {
                    nos.add(Ui.aviso(Ui.Nivel.OK, "Todas as cópias estão em dia.", null));
                } else {
                    VBox lista = new VBox(8, Ui.texto("Precisam de atenção", "subtitulo"));
                    for (SituacaoDaCopia s : x.problemas()) {
                        Button restaurar = Ui.botao("Restaurar a cópia", () -> {
                            if (Dialogos.confirmar(c, "Restaurar a cópia de " + x.nomes().get(s.materiaId()) + "?",
                                    Ui.texto("O arquivo diferente será renomeado para \"(arquivo anterior)\" — nada é "
                                            + "apagado — e a cópia certa será gravada.", "texto2"), "Restaurar")) {
                                fazer("Pasta externa", () -> c.s.copiaExterna().restaurar(c.sessao, s.materiaId()),
                                        r -> "Cópia externa: " + r.estado().descricao() + ".");
                            }
                        }, "leve");
                        restaurar.setAccessibleText("Restaurar a cópia de " + x.nomes().get(s.materiaId()));
                        lista.getChildren().add(linha(Ui.texto(x.nomes().get(s.materiaId()), "rotulo"),
                                Ui.pilula(Ui.maiuscula(s.estado().descricao()), "atencao"),
                                Ui.texto(s.detalheOpcional().orElse(""), "texto2"), Ui.espaco(), restaurar));
                    }
                    nos.add(Ui.cartao(lista));
                }
            }
            return nos;
        });
    }

    // ================================================================== auditoria

    private void auditoria() {
        VBox p = painel("Auditoria");
        if (!p.getChildren().isEmpty() && p.lookup("#lista-auditoria") != null) {
            return;
        }
        List<Usuario> usuarios = c.s.identidade().listar(c.sessao);
        ComboBox<String> usuario = new ComboBox<>();
        usuario.getItems().add("Todos os usuários");
        usuarios.forEach(u -> usuario.getItems().add(u.nome() + " (" + u.login() + ")"));
        usuario.setValue("Todos os usuários");
        usuario.setAccessibleText("Usuário");
        ComboBox<AcaoAuditada> acao = new ComboBox<>();
        acao.getItems().add(null);
        acao.getItems().addAll(AcaoAuditada.values());
        acao.setConverter(TelaMaterias.conversor(AcaoAuditada::descricao));
        acao.setPromptText("Todas as ações");
        acao.setAccessibleText("Ação");
        DatePicker de = Dialogos.data(null);
        DatePicker ate = Dialogos.data(null);
        de.setAccessibleText("De");
        ate.setAccessibleText("Até");
        VBox lista = new VBox();
        lista.setId("lista-auditoria");
        Runnable consultar = () -> {
            int iu = usuario.getSelectionModel().getSelectedIndex();
            ZoneId fuso = c.s.calendario().fuso();
            LocalDate d1 = de.getValue();
            LocalDate d2 = ate.getValue();
            FiltroDeAuditoria f;
            try {
                f = new FiltroDeAuditoria(null, null, iu <= 0 ? null : usuarios.get(iu - 1).id(),
                        acao.getValue() == null ? Set.of() : Set.of(acao.getValue()),
                        d1 == null ? null : d1.atStartOfDay(fuso).toInstant(),
                        d2 == null ? null : d2.plusDays(1).atStartOfDay(fuso).toInstant(),
                        FiltroDeAuditoria.LIMITE_PADRAO, false);
            } catch (IllegalArgumentException e) {
                lista.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, "Período inválido."));
                return;
            }
            lista.getChildren().setAll(Aplicativo.carregando("Consultando…"));
            Ui.emSegundoPlano(() -> c.s.auditoria().listar(c.sessao, f), (List<EventoDeAuditoria> ev) -> lista.getChildren()
                    .setAll(new VBox(10, Ui.texto(ev.size() + " registro(s), mais recentes primeiro"
                            + (ev.size() == FiltroDeAuditoria.LIMITE_PADRAO ? " (os " + FiltroDeAuditoria.LIMITE_PADRAO
                                    + " primeiros; use o relatório para ver todos)" : ""), "texto2"),
                            Ui.cartao(TelaMaterias.auditoria(c, ev)))),
                    e -> lista.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
        };
        Button ver = Ui.primario("Consultar", consultar);
        Button relatorio = Ui.botao("Exportar relatório…", () -> c.irPara("relatorios"), "leve");
        p.getChildren().setAll(linha(usuario, acao, new Label("de"), de, new Label("até"), ate, ver, Ui.espaco(),
                relatorio), lista);
        consultar.run();
    }

    // ================================================================== pesquisa e alertas

    private record Pesquisa(int limiar, ServicoDePesquisa.SituacaoDosTextos textos) {
    }

    private void pesquisa() {
        montar("Pesquisa e alertas", () -> new Pesquisa(c.s.semelhanca().limiar(c.sessao),
                c.s.pesquisa().situacaoDosTextos(c.sessao)), x -> {
                    List<Node> nos = new ArrayList<>();
                    Slider nota = new Slider(ServicoDeSemelhanca.LIMIAR_MINIMO, ServicoDeSemelhanca.LIMIAR_MAXIMO, x.limiar());
                    nota.setMajorTickUnit(10);
                    nota.setMinorTickCount(1);
                    nota.setSnapToTicks(true);
                    nota.setShowTickLabels(true);
                    nota.setShowTickMarks(true);
                    nota.setPrefWidth(420);
                    nota.setAccessibleText("Nota mínima do alerta de semelhança");
                    Label valor = Ui.texto(String.valueOf(x.limiar()), "rotulo");
                    nota.valueProperty().addListener((o, a, n) -> valor.setText(String.valueOf(Math.round(n.doubleValue()))));
                    Button salvar = Ui.primario("Salvar", () -> fazer("Pesquisa e alertas", () -> {
                        c.s.semelhanca().configurarLimiar(c.sessao, (int) Math.round(nota.getValue()));
                        return Boolean.TRUE;
                    }, r -> "Nota mínima alterada para " + Math.round(nota.getValue()) + "."));
                    nos.add(Ui.cartao(Ui.texto("Alerta de ementas semelhantes", "subtitulo"), Ui.texto("Ao protocolar "
                            + "e ao corrigir, ementas com nota igual ou acima desta pedem confirmação. A nota vai de 0 a "
                            + "100 e não é probabilidade. Mais baixa = mais alertas.", "texto2"),
                            linha(nota, valor, salvar)));

                    ServicoDePesquisa.SituacaoDosTextos st = x.textos();
                    GridPane g = grade();
                    TelaMaterias.linha(g, 0, "Com texto pesquisável", String.valueOf(st.materias(TextoDoPdf.Situacao.COM_TEXTO)));
                    TelaMaterias.linha(g, 1, "Com páginas digitalizadas", String.valueOf(st.materias(TextoDoPdf.Situacao.PARCIAL)));
                    TelaMaterias.linha(g, 2, "Digitalizadas, sem texto", String.valueOf(st.materias(TextoDoPdf.Situacao.SEM_TEXTO)));
                    TelaMaterias.linha(g, 3, "Leitura falhou", String.valueOf(st.materias(TextoDoPdf.Situacao.FALHOU)));
                    TelaMaterias.linha(g, 4, "Aguardando leitura", String.valueOf(st.pendentes()));
                    TelaMaterias.linha(g, 5, "Aguardando OCR", st.aguardandoOcr() + st.ocrIndisponivel()
                            .map(m -> " (OCR indisponível: " + m + ")").orElse(""));
                    Button ler = Ui.botao("Ler os pendentes", () -> fazer("Pesquisa e alertas", () -> {
                        int n = 0;
                        int lidos;
                        while ((lidos = c.s.pesquisa().lerPendentes(c.sessao, 50)) > 0) {
                            n += lidos;
                        }
                        return n;
                    }, n -> n + " PDF(s) lidos."), "leve");
                    ler.setDisable(st.pendentes() == 0);
                    Button ocr = Ui.botao("Fazer o OCR agora", () -> {
                        painel("Pesquisa e alertas").getChildren().add(0, Aplicativo.carregando(
                                "Reconhecendo o texto das páginas digitalizadas (alguns segundos por página)…"));
                        fazer("Pesquisa e alertas", () -> {
                            int n = 0;
                            int feitos;
                            while ((feitos = c.s.pesquisa().fazerOcr(c.sessao, 5, t -> { })) > 0) {
                                n += feitos;
                            }
                            return n;
                        }, n -> "OCR feito em " + n + " PDF(s).");
                    }, "leve");
                    ocr.setDisable(st.aguardandoOcr() == 0 || st.ocrIndisponivel().isPresent());
                    nos.add(Ui.cartao(Ui.texto("Texto dos PDFs para a pesquisa", "subtitulo"), Ui.texto("O OCR é feito "
                            + "neste computador; nada é enviado para fora.", "texto2"), g, linha(ler, ocr)));
                    return nos;
                });
    }

    // ================================================================== diagnóstico (suporte)

    private void diagnostico() {
        VBox p = painel("Diagnóstico");
        if (!p.getChildren().isEmpty()) {
            return;
        }
        VBox resultado = new VBox(12);
        Button rapido = Ui.primario("Diagnóstico rápido", () -> diagnosticar(resultado, false));
        Button completo = Ui.botao("Diagnóstico completo", () -> diagnosticar(resultado, true), "leve");
        p.getChildren().setAll(Ui.texto("Só lê e aponta; nada é corrigido automaticamente. O rápido confere o banco, a "
                + "existência dos PDFs, o relógio, o backup e as contas; o completo também a estrutura inteira do banco e "
                + "o SHA-256 de cada PDF (pode demorar).", "texto2"), linha(rapido, completo), resultado);
    }

    private void diagnosticar(VBox resultado, boolean completo) {
        Label progresso = Ui.texto(completo ? "Conferindo tudo; com muitos PDFs, leva alguns minutos…" : "Conferindo…",
                "texto2");
        resultado.getChildren().setAll(Aplicativo.carregando(""), progresso);
        Ui.emSegundoPlano(() -> c.s.diagnostico().executar(c.sessao, completo, n -> {
            if (n % 100 == 0) {
                javafx.application.Platform.runLater(() -> progresso.setText(n + " PDFs conferidos…"));
            }
        }), d -> {
            VBox itens = new VBox(8);
            String area = null;
            for (ServicoDeDiagnostico.Item i : d.itens()) {
                if (!i.area().equals(area)) {
                    area = i.area();
                    itens.getChildren().add(Ui.texto(area, "subtitulo"));
                }
                String estilo = switch (i.gravidade()) {
                    case OK -> "ok";
                    case INFORMACAO -> "info";
                    case AVISO -> "atencao";
                    case PROBLEMA -> "erro";
                };
                Label det = Ui.texto(i.titulo() + ": " + i.detalhe(), "texto2");
                det.setWrapText(true);
                HBox l = linha(Ui.pilula(Ui.maiuscula(i.gravidade().descricao()), estilo), det);
                itens.getChildren().add(l);
            }
            Button gravar = Ui.botao("Gravar em arquivo de texto", () -> Ui.emSegundoPlano(() -> c.s.diagnostico()
                    .gravar(c.sessao, d), arq -> {
                        if (Dialogos.confirmar(c, "Relatório gravado", Ui.texto(arq + "\n\nSem nomes, logins nem ementas.",
                                "texto2"), "Abrir")) {
                            c.abrir(arq);
                        }
                    }, e -> resultado.getChildren().add(0, Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e)))), "leve");
            resultado.getChildren().setAll(Ui.aviso(d.quantos(ServicoDeDiagnostico.Gravidade.PROBLEMA) > 0 ? Ui.Nivel.ERRO
                    : d.quantos(ServicoDeDiagnostico.Gravidade.AVISO) > 0 ? Ui.Nivel.ATENCAO : Ui.Nivel.OK,
                    "Resultado: " + d.resumo() + ".", null), Ui.cartao(itens), gravar);
        }, e -> resultado.getChildren().setAll(Ui.aviso(Ui.Nivel.ERRO, null, c.falha(e))));
    }
}
