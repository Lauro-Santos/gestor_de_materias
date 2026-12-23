package gestormaterias.console;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.backup.ServicoDeBackup;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import gestormaterias.dominio.backup.PoliticaDeBackup;
import gestormaterias.dominio.backup.RegistroDeBackup;
import gestormaterias.dominio.backup.TipoDeBackup;
import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.aplicacao.relatorios.FiltroDoRelatorioDeAuditoria;
import gestormaterias.aplicacao.relatorios.FormatoDeRelatorio;
import gestormaterias.aplicacao.relatorios.Periodo;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.aplicacao.relatorios.TipoDeRelatorio;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.OrdemDaPesquisa;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import java.time.LocalDate;
import java.util.Objects;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.extracao.ExtracaoAssistida;
import gestormaterias.dominio.externa.SituacaoDaCopia;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao;
import gestormaterias.dominio.identidade.ContaBloqueada;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.instituicao.CampoDoSelo;
import gestormaterias.dominio.instituicao.Cnpj;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.FormatoNumero;
import gestormaterias.dominio.numeracao.Sequencia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.FormaDeEntrega;
import gestormaterias.dominio.semelhanca.Semelhanca;
import gestormaterias.dominio.semelhanca.LeiSemelhante;
import gestormaterias.aplicacao.acervo.ServicoDeAcervo;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico;
import gestormaterias.dominio.acervo.DadosDaLei;
import gestormaterias.dominio.acervo.FiltroDeLeis;
import gestormaterias.dominio.acervo.Lei;
import gestormaterias.dominio.acervo.PlanilhaDeLeis;
import gestormaterias.dominio.acervo.SituacaoDaLei;
import gestormaterias.dominio.acervo.TipoNormativo;
import gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar;
import gestormaterias.aplicacao.documentos.SobreposicaoAConfirmar;
import gestormaterias.aplicacao.documentos.SobreposicaoDoSelo;
import gestormaterias.aplicacao.numeracao.ExercicioAConfirmar;
import gestormaterias.aplicacao.materias.AutoresDeOutroExercicio;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca;
import gestormaterias.dominio.selo.LeitorDeSvg;
import gestormaterias.dominio.selo.LogoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Console de testes: menu em texto para experimentar o que já foi implementado.
 *
 * <p><b>Não é a interface definitiva</b> (documento mestre, §11: a interface depende de
 * autorização). Serve para o usuário testar, de tempos em tempos, as regras já construídas, com
 * um banco separado do que um dia será o de produção.
 */
public final class ConsoleDeTestes {
    private static final DateTimeFormatter DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATA_HORA_SEGUNDOS = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");

    private final Servicos s;
    private final Terminal t;
    private final Path pastaDeDados;
    private Sessao sessao;
    /** Último filtro pesquisado, para exportar o resultado ou usar nos relatórios. */
    private FiltroDeMaterias ultimoFiltro;
    /** Restauração agendada: o console fecha o sistema e o abre de novo, para a troca do banco. */
    private boolean reiniciar;

    private ConsoleDeTestes(Servicos servicos, Terminal terminal, Path pastaDeDados) {
        this.s = servicos;
        this.t = terminal;
        this.pastaDeDados = pastaDeDados;
    }

    public static void main(String[] args) {
        Terminal terminal = new Terminal();
        Path pasta = gestormaterias.PastaDeDados.resolver(args);
        boolean abrir = true;
        while (abrir) {
            abrir = false;
            Sistema sistema;
            try {
                sistema = Sistema.abrir(pasta);
            } catch (ErroDeDominio e) {
                terminal.linha("Não foi possível abrir: " + e.getMessage());
                System.exit(1);
                return;
            }
            try (sistema) {
                abrir = sessaoDoConsole(sistema, terminal, pasta);
            } catch (Terminal.FimDaEntrada e) {
                terminal.linha();
            }
        }
        terminal.linha("Até logo.");
    }

    /** @return {@code true} se for preciso reabrir o sistema (restauração agendada) */
    private static boolean sessaoDoConsole(Sistema sistema, Terminal terminal, Path pasta) {
        terminal.linha("==============================================================");
        terminal.linha(" CONSOLE DE TESTES - Protocola");
        terminal.linha(" Ferramenta provisória para testes. NÃO é a interface definitiva.");
        terminal.linha("==============================================================");
        terminal.linha("Pasta de dados: " + pasta);
        terminal.linha("Fuso institucional: " + sistema.servicos().calendario().fuso());
        sistema.restauracaoNaAbertura().ifPresent(info -> {
            terminal.linha("RESTAURAÇÃO APLICADA: dados do backup de " + sistema.servicos().calendario().local(
                    Instant.parse(info.get("backup_criado_em"))).format(DATA_HORA) + ", pedida por "
                    + info.get("solicitado_por") + ".");
            terminal.linha("  O banco anterior ficou guardado em: " + info.get("copia_preventiva"));
        });
        if (sistema.reservasDescartadasNaAbertura() > 0) {
            terminal.linha("Recuperação: " + sistema.reservasDescartadasNaAbertura()
                    + " reserva(s) pendente(s) de uma falha anterior foram descartadas.");
        }
        var copias = sistema.copiasNaAbertura();
        if (copias.emDia() > 0) {
            terminal.linha("Pasta externa: " + copias.emDia() + " cópia(s) pendente(s) gravada(s) agora.");
        }
        if (!copias.comProblema().isEmpty()) {
            terminal.linha("Pasta externa: " + copias.comProblema().size()
                    + " matéria(s) com cópia pendente ou em conflito (veja a opção 11).");
        }
        var automatico = sistema.servicos().backup().executarSeDevido();
        automatico.feito().ifPresent(r -> terminal.linha("Backup automático " + r.manifesto().tipo().descricao()
                + " feito: " + r.arquivo().getFileName() + " (" + ServicoDeBackup.tamanho(r.tamanho()) + ")"
                + (r.removidos().isEmpty() ? "" : "; " + r.removidos().size() + " antigo(s) apagado(s)") + "."));
        automatico.falha().ifPresent(f -> terminal.linha("BACKUP AUTOMÁTICO NÃO FEITO: " + f));
        var apagadas = sistema.servicos().backup().limparCopiasPreventivas();
        if (!apagadas.isEmpty()) {
            terminal.linha("Limpeza: " + apagadas.size() + " cópia(s) preventiva(s) do banco com mais de "
                    + ServicoDeBackup.DIAS_DAS_COPIAS_PREVENTIVAS + " dias apagada(s).");
        }
        sistema.servicos().backup().verificarSeDevido().ifPresent(v -> {
            terminal.linha("Verificação periódica dos backups: " + v.verificados() + " relido(s) por inteiro"
                    + (v.comProblema().isEmpty() ? ", todos íntegros" : "")
                    + (v.pendentes() > 0 ? "; " + v.pendentes() + " ficam para a próxima abertura" : "") + ".");
            v.comProblema().forEach(p -> terminal.linha("BACKUP COM PROBLEMA: " + p.arquivo().getFileName()
                    + " - " + p.problema()));
        });
        ConsoleDeTestes console = new ConsoleDeTestes(sistema.servicos(), terminal, pasta);
        console.iniciar();
        if (console.reiniciar) {
            terminal.linha();
            terminal.linha("Reabrindo para aplicar a restauração...");
        }
        return console.reiniciar;
    }

    // ------------------------------------------------------------------ menu principal

    private void iniciar() {
        if (s.identidade().precisaConfiguracaoInicial()) {
            configuracaoInicial();
            if (reiniciar) {
                return;
            }
        }
        while (entrar()) {
            executar();
            sessao = null;
            if (reiniciar) {
                return;
            }
        }
    }

    // ------------------------------------------------------------------ acesso

    private void configuracaoInicial() {
        t.linha();
        t.linha("=== CONFIGURAÇÃO INICIAL ===");
        t.linha("Banco novo, sem usuários. Crie a conta de SUPORTE (manutenção) e a do primeiro ADMINISTRADOR.");
        t.linha("Senhas: ao menos 8 caracteres, diferentes do login. Elas não aparecem enquanto você digita.");
        t.linha("Se este computador substitui outro, você pode restaurar um backup em vez de criar as contas.");
        if (t.perguntar("C = criar as contas, R = restaurar um backup [C]: ").equalsIgnoreCase("r")) {
            tentar(this::restaurarEmInstalacaoNova);
            if (reiniciar) {
                return;
            }
        }
        while (true) {
            try {
                t.linha();
                t.linha("Conta de suporte:");
                NovaConta suporte = lerNovaConta();
                t.linha("Conta do administrador:");
                NovaConta adm = lerNovaConta();
                s.identidade().configurarPrimeiroAcesso(suporte, adm);
                t.linha("Contas criadas. Agora entre com uma delas.");
                return;
            } catch (Terminal.FimDaEntrada e) {
                throw e;
            } catch (ErroDeDominio e) {
                t.linha(">> Não foi possível: " + e.getMessage() + ". Vamos de novo.");
            }
        }
    }

    private NovaConta lerNovaConta() {
        String login = t.perguntar("  Login: ");
        String nome = t.perguntar("  Nome completo: ");
        String senha = lerSenhaNova("  Senha: ");
        return new NovaConta(login, nome, senha);
    }

    private String lerSenhaNova(String pergunta) {
        while (true) {
            String senha = t.perguntarSenha(pergunta);
            String repetida = t.perguntarSenha("  Repita a senha: ");
            if (senha.equals(repetida)) {
                return senha;
            }
            t.linha("  As senhas não conferem; digite de novo.");
        }
    }

    /** Tela de entrada. Devolve {@code false} se o usuário escolheu sair do console. */
    private boolean entrar() {
        while (true) {
            t.linha();
            t.linha("=== ENTRAR === (login vazio fecha o console; ? recupera o acesso com o código de recuperação)");
            String login = t.perguntar("Login: ");
            if (login.isEmpty()) {
                return false;
            }
            if (login.equals("?")) {
                recuperarAcesso();
                continue;
            }
            String senha = t.perguntarSenha("Senha: ");
            try {
                sessao = s.identidade().entrar(login, senha);
            } catch (ContaBloqueada e) {
                t.linha(">> " + e.getMessage() + " (bloqueio termina em " + dataHora(e.ate()) + ")");
                continue;
            } catch (ErroDeDominio e) {
                t.linha(">> " + e.getMessage());
                continue;
            }
            t.linha("Olá, " + sessao.nome() + " (" + sessao.papel().descricao() + ").");
            if (sessao.trocarSenha()) {
                t.linha("Sua senha é temporária. Escolha uma senha nova para continuar.");
                if (!trocarSenha(senha)) {
                    sessao = null;
                    continue;
                }
            }
            if (sessao.papel().gestor()) {
                avisosDeBackup();
                for (CodigoDeRecuperacao.Tipo tipo : s.identidade().codigosDeRecuperacaoAusentes(sessao)) {
                    t.linha("AVISO: não há código de recuperação " + tipo.descricao() + " guardado. Sem ele, se as senhas"
                            + " se perderem, não há como voltar a entrar. Gere em Usuários (9), opção K.");
                }
            }
            return true;
        }
    }

    /** Tela de recuperação: código, login e senha nova, sem entrar no sistema (§7). */
    private void recuperarAcesso() {
        t.linha();
        t.linha("=== RECUPERAR O ACESSO ===");
        t.linha("Use o código de recuperação impresso ou anotado quando foi gerado. Ele vale uma vez só.");
        String qual = t.perguntar("S = código do suporte, C = código da Câmara (administrador), vazio = voltar: ")
                .toLowerCase();
        CodigoDeRecuperacao.Tipo tipo = switch (qual) {
            case "s" -> CodigoDeRecuperacao.Tipo.SUPORTE;
            case "c" -> CodigoDeRecuperacao.Tipo.CAMARA;
            default -> null;
        };
        if (tipo == null) {
            return;
        }
        String codigo = t.perguntarSenha("Código de recuperação (com ou sem os hífens): ");
        String login = t.perguntar("Login da conta " + (tipo == CodigoDeRecuperacao.Tipo.SUPORTE ? "de suporte" : "de administrador")
                + " que vai receber a senha nova: ");
        String nova = lerSenhaNova("Senha nova: ");
        try {
            s.identidade().recuperarAcesso(tipo, codigo, login, nova);
            t.linha("Senha definida. O código usado deixou de valer: depois de entrar, gere outro (Usuários, opção K).");
        } catch (ContaBloqueada e) {
            t.linha(">> Recuperação bloqueada por códigos errados até " + dataHora(e.ate()) + ".");
        } catch (ErroDeDominio e) {
            t.linha(">> Não foi possível: " + e.getMessage());
        }
    }

    private void gerarCodigoDeRecuperacao() {
        CodigoDeRecuperacao.Tipo tipo = CodigoDeRecuperacao.Tipo.CAMARA;
        if (sessao.papel() == Papel.SUPORTE) {
            String qual = ler("S = código do suporte, C = código da Câmara: ").toLowerCase();
            tipo = qual.equals("s") ? CodigoDeRecuperacao.Tipo.SUPORTE : CodigoDeRecuperacao.Tipo.CAMARA;
        }
        t.linha("O código " + tipo.descricao() + " permite definir uma senha nova para "
                + (tipo == CodigoDeRecuperacao.Tipo.SUPORTE ? "uma conta de suporte" : "um administrador")
                + " sem saber a senha atual. Um código novo substitui o anterior.");
        String senha = t.perguntarSenha("Sua senha, para confirmar: ");
        String codigo = s.identidade().gerarCodigoDeRecuperacao(sessao, senha, tipo);
        t.linha();
        t.linha("   CÓDIGO DE RECUPERAÇÃO " + tipo.descricao().toUpperCase(java.util.Locale.ROOT) + ":  " + codigo);
        t.linha();
        t.linha("Anote ou imprima e guarde em lugar seguro, longe do computador. Ele não será mostrado de novo.");
        t.linha("Quem tiver o código consegue trocar a senha; vale uma única vez.");
    }

    /** @param atual senha atual já conhecida (primeiro acesso), ou {@code null} para perguntar */
    private boolean trocarSenha(String atual) {
        try {
            String a = atual != null ? atual : t.perguntarSenha("Senha atual: ");
            String nova = lerSenhaNova("Nova senha: ");
            sessao = s.identidade().trocarMinhaSenha(sessao, a, nova);
            t.linha("Senha alterada.");
            return true;
        } catch (ErroDeDominio e) {
            t.linha(">> Não foi possível: " + e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------ menu principal

    private void executar() {
        while (true) {
            t.linha();
            t.linha("--- MENU PRINCIPAL --- usuário: " + sessao.login() + " (" + sessao.papel().descricao()
                    + ") | exercício atual: " + s.materias().exercicioAtual());
            t.linha(" 1  Tipos de matéria");
            t.linha(" 2  Autores");
            t.linha(" 3  Protocolar matéria (importar PDF, rascunhos)");
            t.linha(" 4  Listar matérias");
            t.linha(" 5  Ver matéria e histórico de versões");
            t.linha(" 6  Corrigir matéria");
            t.linha(" 7  Cancelar matéria");
            t.linha(" 8  Situação da numeração");
            t.linha(" 11 Pasta externa (cópias para o site e a tramitação)");
            t.linha(" 13 Pesquisar e relatórios (PDF, CSV, XLSX)");
            t.linha(" 15 Acervo de leis (cadastro, planilha, pesquisa)");
            t.linha(" 12 Dados da Câmara (selo e comprovante)"
                    + (s.instituicao().vigente(sessao).isEmpty() ? "  << ainda não preenchidos" : ""));
            if (sessao.papel().gestor()) {
                t.linha(" 9  Usuários");
                t.linha(" 10 Auditoria");
                t.linha(" 14 Backup e restauração");
            }
            if (sessao.papel() == Papel.SUPORTE) {
                t.linha(" 16 Diagnóstico técnico (suporte)");
            }
            t.linha(" S  Trocar minha senha");
            t.linha(" 0  Sair da conta");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0")) {
                return;
            }
            tentar(() -> {
                switch (op) {
                    case "9" -> menuUsuarios();
                    case "10" -> auditoria(FiltroDeAuditoria.recentes(50));
                    case "s" -> trocarSenha(null);
                    case "1" -> menuTipos();
                    case "2" -> menuAutores();
                    case "3" -> protocolar();
                    case "4" -> listarMaterias();
                    case "5" -> verMateria();
                    case "6" -> corrigir();
                    case "7" -> cancelar();
                    case "8" -> numeracao();
                    case "11" -> menuPastaExterna();
                    case "12" -> menuDadosDaCamara();
                    case "13" -> menuPesquisa();
                    case "14" -> menuBackup();
                    case "15" -> menuAcervo();
                    case "16" -> diagnostico();
                    default -> t.linha("Opção inválida.");
                }
            });
            if (reiniciar) {
                return;
            }
        }
    }

    /**
     * Executa uma ação mostrando erros de regra como mensagem, sem encerrar o console.
     *
     * @return se a ação terminou sem erro
     */
    private boolean tentar(Runnable acao) {
        try {
            acao.run();
            return true;
        } catch (Terminal.FimDaEntrada e) {
            throw e;
        } catch (Desistencia e) {
            t.linha("Operação cancelada; nada foi alterado.");
            return false;
        } catch (ContaBloqueada e) {
            t.linha(">> " + e.getMessage() + " (bloqueio termina em " + dataHora(e.ate()) + ")");
            return false;
        } catch (ErroDeDominio e) {
            t.linha(">> Não foi possível: " + e.getMessage());
            return false;
        } catch (RuntimeException e) {
            s.registro().erro("erro.inesperado", null, e);
            t.linha(">> ERRO INESPERADO (anote e me envie; também ficou no log técnico): " + e);
            for (Throwable c = e.getCause(); c != null; c = c.getCause()) {
                t.linha("   causa: " + c);
            }
            return false;
        }
    }

    /** O usuário digitou "-" para desistir da operação em andamento. */
    private static final class Desistencia extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    // ------------------------------------------------------------------ tipos

    private void menuTipos() {
        while (true) {
            t.linha();
            t.linha("--- TIPOS DE MATÉRIA ---");
            List<TipoDeMateria> tipos = s.tipos().listar(sessao, true);
            mostrarTipos(tipos);
            t.linha(" c  cadastrar   a  alterar   d  ativar/desativar   s  selo padrão"
                    + "   l  comparar com as leis do acervo");
            t.linha(" x  excluir (só nunca usado; administrador ou suporte)   0  voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty()) {
                return;
            }
            tentar(() -> {
                switch (op) {
                    case "c" -> {
                        t.linha("(digite - em qualquer pergunta para desistir)");
                        String nome = ler("Nome: ");
                        String sigla = ler("Sigla (ex.: PL; vazio = sem sigla): ");
                        String descricao = ler("Descrição (opcional): ");
                        TipoDeMateria novo = s.tipos().cadastrar(sessao, nome, sigla, descricao);
                        t.linha("Cadastrado: " + descreverTipo(novo));
                    }
                    case "a" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        t.linha("(Enter mantém o valor atual)");
                        String nome = lerOuManter("Nome [" + tipo.nome() + "]: ", tipo.nome());
                        String sigla = lerOuManter("Sigla [" + tipo.sigla().orElse("") + "]: ",
                                tipo.sigla().orElse(""));
                        String desc = lerOuManter("Descrição [" + tipo.descricao().orElse("") + "]: ",
                                tipo.descricao().orElse(""));
                        t.linha("Alterado: " + descreverTipo(s.tipos().alterar(sessao, tipo.id(), nome, sigla, desc)));
                    }
                    case "d" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        TipoDeMateria r = s.tipos().ativar(sessao, tipo.id(), !tipo.ativo());
                        t.linha((r.ativo() ? "Ativado: " : "Desativado: ") + r.nome());
                    }
                    case "s" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        ConfiguracaoDoSelo atual = s.tipos().seloPadrao(sessao, tipo.id());
                        t.linha("Selo padrão de " + tipo.nome() + ": " + atual.modelo().descricao()
                                + ", posição " + atual.padrao().codigo());
                        t.linha("(cada rascunho deste tipo começa com este selo; dá para ajustar no rascunho)");
                        t.linha("Digite G para voltar ao selo geral (" + ConfiguracaoDoSelo.PADRAO.modelo().descricao()
                                + ", " + ConfiguracaoDoSelo.PADRAO.padrao().codigo() + ") ou Enter para escolher.");
                        String resp = ler("Opção: ");
                        ConfiguracaoDoSelo novo = resp.equalsIgnoreCase("g") ? null : lerSeloPadrao(atual);
                        s.tipos().definirSeloPadrao(sessao, tipo.id(), novo);
                        t.linha("Selo padrão salvo.");
                    }
                    case "l" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        boolean atual = s.tipos().comparaComLeis(sessao, tipo.id());
                        t.linha(tipo.nome() + (atual ? " compara" : " não compara")
                                + " a ementa com as leis do acervo ao protocolar (como nos Projetos de Lei).");
                        String r = ler((atual ? "Desligar" : "Ligar") + " a comparação? (S/N): ");
                        if (r.equalsIgnoreCase("s")) {
                            s.tipos().definirComparaComLeis(sessao, tipo.id(), !atual);
                            t.linha("Comparação com as leis " + (atual ? "desligada." : "ligada."));
                        }
                    }
                    case "x" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        t.linha("Excluir " + descreverTipo(tipo) + "? A exclusão fica registrada na auditoria.");
                        if (!confirmar()) {
                            throw new Desistencia();
                        }
                        s.tipos().excluir(sessao, tipo.id());
                        t.linha("Excluído: " + tipo.nome());
                    }
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    private void mostrarTipos(List<TipoDeMateria> tipos) {
        if (tipos.isEmpty()) {
            t.linha("  (nenhum tipo cadastrado)");
        }
        for (int i = 0; i < tipos.size(); i++) {
            t.linha(String.format("  %2d) %s", i + 1, descreverTipo(tipos.get(i))));
        }
    }

    private static String descreverTipo(TipoDeMateria tipo) {
        return tipo.nome() + tipo.sigla().map(s -> " [" + s + "]").orElse("")
                + (tipo.ativo() ? "" : "  (INATIVO)")
                + tipo.descricao().map(d -> " - " + d).orElse("");
    }

    // ------------------------------------------------------------------ autores

    private void menuAutores() {
        int exercicio = s.materias().exercicioAtual();
        while (true) {
            t.linha();
            t.linha("--- AUTORES DO EXERCÍCIO " + exercicio + " ---");
            List<Autor> autores = s.autores().listar(sessao, exercicio, true);
            mostrarAutores(autores);
            t.linha(" c  cadastrar   a  alterar   d  ativar/desativar   p  copiar de outro exercício");
            t.linha(" x  excluir (só nunca usado; administrador ou suporte)   e  trocar o exercício exibido   0  voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty()) {
                return;
            }
            if (op.equals("e")) {
                Integer novo = lerInteiroOpcional("Exercício (ano): ");
                if (novo != null) {
                    exercicio = novo;
                }
                continue;
            }
            int ex = exercicio;
            tentar(() -> {
                switch (op) {
                    case "c" -> {
                        t.linha("(digite - em qualquer pergunta para desistir)");
                        String nome = ler("Nome: ");
                        NaturezaAutor natureza = lerNatureza(null);
                        Autor a = s.autores().cadastrar(sessao, ex, nome, natureza);
                        t.linha("Cadastrado: " + descreverAutor(a));
                    }
                    case "a" -> {
                        Autor autor = escolher(autores, "Número do autor: ");
                        t.linha("(Enter mantém o valor atual)");
                        String nome = lerOuManter("Nome [" + autor.nome() + "]: ", autor.nome());
                        NaturezaAutor natureza = lerNatureza(autor.natureza());
                        t.linha("Alterado: " + descreverAutor(s.autores().alterar(sessao, autor.id(), nome, natureza)));
                    }
                    case "d" -> {
                        Autor autor = escolher(autores, "Número do autor: ");
                        Autor r = s.autores().ativar(sessao, autor.id(), !autor.ativo());
                        t.linha((r.ativo() ? "Ativado: " : "Desativado: ") + r.nome());
                    }
                    case "x" -> {
                        Autor autor = escolher(autores, "Número do autor: ");
                        t.linha("Excluir " + descreverAutor(autor) + "? A exclusão fica registrada na auditoria.");
                        if (!confirmar()) {
                            throw new Desistencia();
                        }
                        s.autores().excluir(sessao, autor.id());
                        t.linha("Excluído: " + autor.nome());
                    }
                    case "p" -> copiarAutores(ex);
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    private void copiarAutores(int destino) {
        Integer origem = lerInteiroOpcional("Copiar de qual exercício (ano)? ");
        if (origem == null) {
            return;
        }
        List<Autor> candidatos = s.autores().listar(sessao, origem, false);
        if (candidatos.isEmpty()) {
            t.linha("Não há autores ativos em " + origem + ".");
            return;
        }
        t.linha("Autores ativos de " + origem + ":");
        mostrarAutores(candidatos);
        String resp = ler("Quais copiar para " + destino + "? (números separados por vírgula, ou T para todos): ");
        List<Autor> escolhidos = resp.equalsIgnoreCase("t") ? candidatos : escolherVarios(candidatos, resp);
        t.linha("Serão copiados " + escolhidos.size() + " autor(es) para " + destino + ".");
        if (!confirmar()) {
            throw new Desistencia();
        }
        List<Autor> copiados = s.autores().copiar(sessao, escolhidos.stream().map(Autor::id).toList(), destino);
        t.linha("Copiados: " + copiados.size());
    }

    private NaturezaAutor lerNatureza(NaturezaAutor atual) {
        String sufixo = atual == null ? "" : " [" + (atual == NaturezaAutor.PESSOA ? "P" : "O") + "]";
        while (true) {
            String r = ler("Natureza: P = pessoa, O = órgão" + sufixo + ": ").toLowerCase();
            if (r.isEmpty() && atual != null) {
                return atual;
            }
            if (r.equals("p")) {
                return NaturezaAutor.PESSOA;
            }
            if (r.equals("o")) {
                return NaturezaAutor.ORGAO;
            }
            t.linha("Responda P ou O.");
        }
    }

    private void mostrarAutores(List<Autor> autores) {
        if (autores.isEmpty()) {
            t.linha("  (nenhum autor)");
        }
        for (int i = 0; i < autores.size(); i++) {
            t.linha(String.format("  %2d) %s", i + 1, descreverAutor(autores.get(i))));
        }
    }

    private static String descreverAutor(Autor a) {
        return a.nome() + " (" + (a.natureza() == NaturezaAutor.PESSOA ? "pessoa" : "órgão") + ")"
                + (a.ativo() ? "" : "  (INATIVO)");
    }

    // ------------------------------------------------------------------ matérias

    /** Avisa logo de início, antes de pedir dados, que o usuário não pode fazer a operação. */
    private void exigir(Permissao permissao) {
        if (!s.identidade().pode(sessao, permissao)) {
            throw new ErroDeDominio("você não tem permissão para " + permissao.descricao());
        }
    }

    // ------------------------------------------------------------------ protocolo (PDF e rascunhos)

    private void protocolar() {
        exigir(Permissao.PROTOCOLAR);
        while (true) {
            List<Rascunho> abertos = s.rascunhos().abertos(sessao);
            t.linha();
            t.linha("--- PROTOCOLAR: importar PDF e preparar o rascunho (exercício " + s.materias().exercicioAtual()
                    + ") ---");
            t.linha("Rascunhos abertos (não consomem número): " + (abertos.isEmpty() ? "nenhum" : abertos.size()));
            for (int i = 0; i < abertos.size(); i++) {
                t.linha(String.format("  %2d) %s", i + 1, descreverRascunho(abertos.get(i))));
            }
            t.linha(" I  Importar um PDF");
            t.linha(" número  Abrir o rascunho");
            t.linha(" 0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.equals("-") || op.isEmpty()) {
                return;
            }
            tentar(() -> {
                if (op.equals("i")) {
                    importarPdf();
                } else {
                    abrirRascunho(item(abertos, op));
                }
            });
        }
    }

    /**
     * Mostra a sugestão da extração assistida e grava só o que a pessoa aceitar (revisão humana,
     * §3). Campos recusados ficam como estavam.
     */
    private Rascunho extracaoAssistida(Rascunho r) {
        ServicoDeRascunhos.Extracao x = s.rascunhos().sugerir(sessao, r.id());
        t.linha();
        t.linha("--- EXTRAÇÃO ASSISTIDA --- texto do PDF: " + x.texto().descricao());
        if (x.ocrDisponivel() && t.perguntar("O PDF tem páginas digitalizadas ainda sem OCR. Fazer o OCR agora"
                + " (alguns segundos por página)? (S/N): ").equalsIgnoreCase("s")) {
            t.linha("OCR: " + s.rascunhos().fazerOcr(sessao, r.id()).descricao());
            x = s.rascunhos().sugerir(sessao, r.id());
        }
        ExtracaoAssistida.Sugestao sg = x.sugestao();
        t.linha("Sugestões tiradas do texto do PDF; confira cada uma. Nada é gravado sem a sua confirmação.");
        String tipo = r.tipoId().orElse(null);
        String ementa = r.ementa().orElse(null);
        List<String> autores = r.autorIds();
        if (sg.tipo().isPresent()) {
            t.linha();
            t.linha("Tipo sugerido: " + sg.tipo().get().nome());
            t.linha("   achado em: " + sg.tipo().get().trecho());
            if (t.perguntar("Usar este tipo? (S/N): ").equalsIgnoreCase("s")) {
                tipo = sg.tipo().get().id();
            }
        }
        if (sg.ementa().isPresent()) {
            t.linha();
            t.linha("Ementa sugerida: " + sg.ementa().get());
            String resp = t.perguntar("Usar esta ementa? S = sim, E = editar, N = não: ").toLowerCase();
            if (resp.equals("s")) {
                ementa = sg.ementa().get();
            } else if (resp.equals("e")) {
                String editada = t.perguntar("Ementa (Enter mantém a sugerida): ");
                ementa = editada.isBlank() ? sg.ementa().get() : editada;
            }
        }
        if (!sg.autores().isEmpty()) {
            t.linha();
            t.linha("Autores cadastrados encontrados no texto:");
            for (ExtracaoAssistida.Achado a : sg.autores()) {
                t.linha("   " + a.nome() + "   (achado em: " + a.trecho() + ")");
            }
            if (t.perguntar("Usar estes autores, nesta ordem? (S/N): ").equalsIgnoreCase("s")) {
                autores = sg.autores().stream().map(ExtracaoAssistida.Achado::id).toList();
            }
        }
        if (!sg.nomesNaoCadastrados().isEmpty()) {
            t.linha("Nomes de vereador no texto que não estão entre os autores cadastrados deste exercício: "
                    + String.join("; ", sg.nomesNaoCadastrados()) + ". Se forem autores, cadastre-os (menu 2).");
        }
        sg.numeroNoPdf().ifPresent(n -> t.linha("O PDF traz o número " + n + "; ele não é usado: o número é"
                + " atribuído pelo sistema no protocolo."));
        if (!sg.ausentes().isEmpty()) {
            t.linha("Não encontrado no texto: " + sg.ausentes().stream().sorted()
                    .map(ExtracaoAssistida.Campo::descricao).collect(Collectors.joining(", ")) + " (preencha com E).");
        }
        Rascunho salvo = s.rascunhos().salvar(sessao, r.id(), tipo, ementa, autores);
        t.linha("Rascunho salvo com o que foi aceito.");
        return salvo;
    }

    private void importarPdf() {
        t.linha("Dica: no Windows, arraste o arquivo para esta janela, ou use \"Copiar como caminho\" e cole aqui.");
        Path arquivo = lerCaminho("Caminho do PDF: ");
        ServicoDeRascunhos.Importacao imp = s.rascunhos().importar(sessao, arquivo);
        t.linha();
        if (imp.retomado()) {
            t.linha("Este PDF já tinha um rascunho aberto; ele foi retomado (nenhum rascunho novo foi criado).");
        } else {
            t.linha("PDF importado: " + imp.documento().resumo() + ". Rascunho criado.");
        }
        Rascunho r = imp.rascunho();
        if (!imp.retomado() && !t.perguntar("Extração assistida (sugerir tipo, ementa e autores a partir do texto do PDF)?"
                + " S = assistida, N = preencher à mão [S]: ").equalsIgnoreCase("n")) {
            Rascunho[] novo = {r};
            tentar(() -> novo[0] = extracaoAssistida(novo[0]));
            r = novo[0];
        }
        abrirRascunho(r);
    }

    private void abrirRascunho(Rascunho r0) {
        Rascunho r = r0;
        while (true) {
            Documento doc = s.rascunhos().documento(sessao, r.documentoHash()).orElseThrow();
            t.linha();
            t.linha("=== RASCUNHO: " + r.nomeArquivo() + " ===");
            t.linha("  PDF: " + doc.resumo() + "   SHA-256 " + Documento.abreviar(doc.hash()) + "…");
            avisarAssinatura(doc);
            t.linha("  Arquivo guardado: " + s.rascunhos().caminhoDoPdf(sessao, doc.hash()));
            t.linha("  Tipo: " + r.tipoId().map(this::nomeDoTipo).orElse("(não informado)"));
            t.linha("  Ementa: " + r.ementa().orElse("(não informada)"));
            t.linha("  Autores: " + (r.autorIds().isEmpty() ? "(não informados)"
                    : r.autorIds().stream().map(this::nomeDoAutor).collect(Collectors.joining("; "))));
            boolean comSelo = RecepcaoDePdf.formaPrevista(doc) == FormaDeEntrega.SELO;
            t.linha("  Entrega: " + RecepcaoDePdf.impedimento(doc).map(m -> FormaDeEntrega.COMPROVANTE.descricao() + " (" + m + ")")
                    .orElse(RecepcaoDePdf.dependeDaValidacao(doc)
                            ? "PDF com selo, se a validação das assinaturas permitir; senão, comprovante separado"
                            : FormaDeEntrega.SELO.descricao()));
            if (comSelo) {
                t.linha("  Selo: " + r.selo().descricao());
            }
            t.linha("  Criado em " + dataHora(r.criadoEm()) + ", alterado em " + dataHora(r.alteradoEm()));
            t.linha(" E  Preencher ou alterar os dados");
            t.linha(" X  Extração assistida: sugerir tipo, ementa e autores a partir do texto do PDF");
            if (comSelo) {
                t.linha(" S  Configurar o selo (modelo, posição, ajustes por página)");
            }
            t.linha(" V  Gerar prévia" + (comSelo ? " do PDF com selo" : " do comprovante") + " (não consome número)");
            t.linha(" M  Ver matérias com ementa semelhante (do exercício)");
            t.linha(" P  Protocolar (atribui os números)");
            t.linha(" D  Descartar o rascunho");
            t.linha(" 0  Voltar (o rascunho fica guardado)");
            String op = t.perguntar("Opção: ").toLowerCase();
            switch (op) {
                case "e" -> r = editarRascunho(r);
                case "x" -> {
                    Rascunho[] novo = {r};
                    tentar(() -> novo[0] = extracaoAssistida(novo[0]));
                    r = novo[0];
                }
                case "s" -> {
                    if (comSelo) {
                        r = s.rascunhos().definirSelo(sessao, r.id(), lerSelo(r.selo(), doc.paginas()));
                        t.linha("Selo salvo. Use V para ver a prévia.");
                    } else {
                        t.linha("Opção inválida.");
                    }
                }
                case "v" -> {
                    RecepcaoDePdf.Previa previa;
                    try {
                        previa = s.rascunhos().previa(sessao, r.id());
                    } catch (ErroDeDominio e) {
                        t.linha(">> Não foi possível: " + e.getMessage()); // continua no rascunho
                        continue;
                    }
                    t.linha("Prévia gerada (abra no leitor de PDF; é sobrescrita a cada nova prévia):");
                    t.linha("  " + previa.arquivo());
                    if (previa.sobreposicao() != null) {
                        t.linha("ATENÇÃO: possível conteúdo coberto pelo selo (" + previa.sobreposicao().resumo() + ").");
                    }
                    t.linha("  Entrega: " + previa.forma().descricao()
                            + (previa.motivo() == null ? "" : ". Selo não aplicado: " + previa.motivo()));
                }
                case "m" -> {
                    if (r.ementa().isEmpty()) {
                        t.linha("Preencha a ementa primeiro (opção E).");
                        continue;
                    }
                    String ementa = r.ementa().get();
                    String tipoDoRascunho = r.tipoId().orElse(null);
                    tentar(() -> mostrarAnalise(s.semelhanca().analisar(sessao, ementa, null, tipoDoRascunho)));
                }
                case "p" -> {
                    Materia m = null;
                    Set<String> conferidas = Set.of();
                    SobreposicaoDoSelo sobreposicao = null;
                    while (m == null) {
                        try {
                            m = s.materias().protocolar(sessao, r.id(), conferidas, sobreposicao);
                        } catch (SemelhancasAConfirmar e) {
                            conferidas = conferirSemelhancas(e);
                            if (conferidas == null) {
                                t.linha("Protocolo não feito; nenhum número foi consumido. O rascunho continua aberto.");
                                break;
                            }
                        } catch (SobreposicaoAConfirmar e) {
                            t.linha("ATENÇÃO: " + e.getMessage());
                            if (!confirmar()) {
                                t.linha("Protocolo não feito; ajuste o selo.");
                                break;
                            }
                            sobreposicao = e.sobreposicao();
                        } catch (ExercicioAConfirmar e) {
                            t.linha();
                            t.linha("Primeiro protocolo de " + e.exercicio() + ". Data e hora do computador: "
                                    + dataHora(e.agora()) + ".");
                            t.linha("Confira no relógio: se estiverem erradas, o número e a data oficial sairão errados.");
                            if (!confirmar()) {
                                t.linha("Protocolo não feito. Acerte a data e a hora do computador e tente de novo.");
                                break;
                            }
                            if (!tentar(() -> s.materias().confirmarExercicio(sessao, e.exercicio()))) {
                                break;
                            }
                        } catch (AutoresDeOutroExercicio e) {
                            Rascunho trocado = trocarAutores(r, e);
                            if (trocado == null) {
                                t.linha("Protocolo não feito; nenhum número foi consumido. O rascunho continua aberto.");
                                break;
                            }
                            r = trocado;
                        } catch (ErroDeDominio e) {
                            t.linha(">> Não foi possível: " + e.getMessage() + " (nenhum número foi consumido)");
                            break;
                        }
                    }
                    if (m == null) {
                        continue;
                    }
                    VersaoDaMateria v = m.vigente();
                    t.linha();
                    t.linha("PROTOCOLADA: " + v.identificacao() + "   protocolo geral " + v.protocoloGeral()
                            + "   em " + dataHora(v.dataOficial()));
                    t.linha((v.formaDeEntrega() == FormaDeEntrega.SELO ? "PDF com selo: " : "Comprovante: ")
                            + s.rascunhos().caminhoDoPdf(sessao, v.documentoProtocolado()));
                    mostrarCopia(m.id(), "");
                    return;
                }
                case "d" -> {
                    t.linha("Descartar não consome número; o PDF continua guardado.");
                    if (confirmar()) {
                        s.rascunhos().descartar(sessao, r.id());
                        t.linha("Rascunho descartado.");
                        return;
                    }
                }
                case "0", "-", "" -> {
                    return;
                }
                default -> t.linha("Opção inválida.");
            }
        }
    }

    private Rascunho editarRascunho(Rascunho r) {
        int exercicio = s.materias().exercicioAtual();
        t.linha("(Enter mantém o valor atual; digite - para desistir)");
        List<TipoDeMateria> tipos = s.tipos().listar(sessao, false);
        if (tipos.isEmpty()) {
            t.linha("Não há tipo de matéria ativo: cadastre no menu 1.");
        }
        mostrarTipos(tipos);
        String respTipo = ler("Tipo [" + r.tipoId().map(this::nomeDoTipo).orElse("") + "]: ");
        String tipoId = respTipo.isEmpty() ? r.tipoId().orElse(null) : item(tipos, respTipo).id();
        String ementa = lerOuManter("Ementa [" + r.ementa().map(e -> resumir(e, 60)).orElse("") + "]: ",
                r.ementa().orElse(null));
        List<Autor> autores = s.autores().listar(sessao, exercicio, false);
        if (autores.isEmpty()) {
            t.linha("Não há autor ativo em " + exercicio + ": cadastre no menu 2.");
        }
        mostrarAutores(autores);
        String respAutores = ler("Autores (números separados por vírgula; o primeiro é o principal) [manter]: ");
        List<String> autorIds = respAutores.isEmpty() ? r.autorIds()
                : escolherVarios(autores, respAutores).stream().map(Autor::id).toList();
        Rascunho salvo = s.rascunhos().salvar(sessao, r.id(), tipoId, ementa, autorIds);
        t.linha("Rascunho salvo.");
        return salvo;
    }

    /** Modelo e posição do selo padrão de um tipo (sem ajustes por página, que dependem do PDF). */
    private ConfiguracaoDoSelo lerSeloPadrao(ConfiguracaoDoSelo atual) {
        t.linha("(Enter mantém o valor atual; digite - para desistir)");
        ModeloDeSelo[] modelos = ModeloDeSelo.values();
        for (int i = 0; i < modelos.length; i++) {
            t.linha("   " + (i + 1) + ") " + modelos[i].descricao());
        }
        String respModelo = ler("Modelo [" + atual.modelo().descricao() + "]: ");
        ConfiguracaoDoSelo cfg = respModelo.isEmpty() ? atual : atual.comModelo(item(List.of(modelos), respModelo));
        t.linha("Posição célula:rotação:escala (1 2 3 topo, 4 5 6 meio, 7 8 9 base; ex.: 3, 4:90, 9:0:80)");
        t.linha("ou livre, em mm da esquerda e do topo: L esquerda/topo (ex.: L120/12.5, L20/250:0:80)");
        String respPos = ler("Posição [" + cfg.padrao().codigo() + "]: ");
        return respPos.isEmpty() ? cfg : cfg.comPadrao(PosicaoDoSelo.ler(respPos));
    }

    /** Pergunta modelo, posição de todas as páginas e ajustes individuais; Enter mantém. */
    private ConfiguracaoDoSelo lerSelo(ConfiguracaoDoSelo atual, int paginas) {
        t.linha("(Enter mantém o valor atual; digite - para desistir)");
        ModeloDeSelo[] modelos = ModeloDeSelo.values();
        for (int i = 0; i < modelos.length; i++) {
            t.linha("   " + (i + 1) + ") " + modelos[i].descricao());
        }
        String respModelo = ler("Modelo [" + atual.modelo().descricao() + "]: ");
        ConfiguracaoDoSelo cfg = respModelo.isEmpty() ? atual : atual.comModelo(item(List.of(modelos), respModelo));
        t.linha("Posição: célula:rotação:escala. Células como a página aparece na tela:");
        t.linha("   1 2 3   (topo)");
        t.linha("   4 5 6   (meio)");
        t.linha("   7 8 9   (base)");
        t.linha("Rotação 0, 90, 180 ou 270 (90 = selo em pé, lendo de baixo para cima). Escala de 50 a 200 (%).");
        t.linha("Exemplos: 3 (topo à direita, deitado)   4:90 (em pé na lateral esquerda)   9:0:80");
        t.linha("Posição livre (como arrastar o selo): L esquerda/topo em mm, ponto decimal. Ex.: L120/12.5   L20/250:0:80");
        String respPos = ler("Todas as páginas [" + cfg.padrao().codigo() + "]: ");
        if (!respPos.isEmpty()) {
            cfg = cfg.comPadrao(PosicaoDoSelo.ler(respPos));
        }
        t.linha("Ajustes de páginas específicas (o PDF tem " + paginas + "): página=posição, separados por vírgula;");
        t.linha("\"0\" remove todos os ajustes; \"página=\" (sem posição) volta aquela página ao padrão.");
        String atuais = cfg.ajustes().isEmpty() ? "nenhum" : cfg.codigo().substring(cfg.codigo().lastIndexOf('|') + 1);
        String respAjustes = ler("Ajustes [" + atuais + "]: ");
        if (respAjustes.equals("0")) {
            cfg = cfg.semAjustes();
        } else if (!respAjustes.isEmpty()) {
            for (String item : respAjustes.split(",")) {
                String[] kv = item.split("=", -1);
                if (kv.length != 2) {
                    throw new ErroDeDominio("ajuste inválido: \"" + item.strip() + "\" (use página=posição, ex.: 2=4:90)");
                }
                int pagina;
                try {
                    pagina = Integer.parseInt(kv[0].strip());
                } catch (NumberFormatException e) {
                    throw new ErroDeDominio("página inválida: \"" + kv[0].strip() + "\"");
                }
                cfg = kv[1].isBlank() ? cfg.semAjuste(pagina) : cfg.comAjuste(pagina, PosicaoDoSelo.ler(kv[1]));
            }
        }
        cfg.exigirPaginas(paginas);
        return cfg;
    }

    private String descreverRascunho(Rascunho r) {
        return String.format("%s | %s | %s | %d autor(es) | alterado %s", resumir(r.nomeArquivo(), 30),
                r.tipoId().map(this::nomeDoTipo).orElse("sem tipo"),
                r.ementa().map(e -> resumir(e, 40)).orElse("sem ementa"), r.autorIds().size(),
                dataHora(r.alteradoEm()));
    }

    private void avisarAssinatura(Documento doc) {
        if (doc.assinado()) {
            t.linha("  PDF assinado digitalmente. O original fica guardado intacto. O selo só é entregue se a");
            t.linha("  validação confirmar que as assinaturas continuam íntegras e o permitem (a confiança no");
            t.linha("  certificado não é verificada aqui).");
        }
    }

    private String nomeDoTipo(String id) {
        return s.tipos().listar(sessao, true).stream().filter(tp -> tp.id().equals(id)).findFirst()
                .map(TipoDeMateria::nome).orElse("(tipo não encontrado)");
    }

    private String nomeDoAutor(String id) {
        return s.autores().listar(sessao, s.materias().exercicioAtual(), true).stream()
                .filter(a -> a.id().equals(id)).findFirst().map(Autor::nome).orElse("(autor de outro exercício)");
    }

    /** Caminho digitado, colado ou arrastado para a janela: tira aspas e espaços das pontas. */
    private Path lerCaminho(String pergunta) {
        return caminho(ler(pergunta));
    }

    private Path caminho(String resposta) {
        String r = resposta.strip();
        if (r.startsWith("& ")) {
            r = r.substring(2).strip(); // PowerShell: & 'C:\...'
        }
        if (r.length() >= 2 && (r.startsWith("\"") && r.endsWith("\"") || r.startsWith("'") && r.endsWith("'"))) {
            r = r.substring(1, r.length() - 1);
        }
        if (r.isEmpty()) {
            throw new Desistencia();
        }
        Path p;
        try {
            p = Path.of(r);
        } catch (InvalidPathException e) {
            throw new ErroDeDominio("caminho inválido: " + r);
        }
        if (!Files.isRegularFile(p)) {
            throw new ErroDeDominio("arquivo não encontrado: " + r);
        }
        return p;
    }

    private void listarMaterias() {
        int exercicio = escolherExercicio();
        List<Materia> lista = s.materias().listar(sessao, exercicio);
        t.linha();
        t.linha("--- MATÉRIAS DE " + exercicio + " (" + lista.size() + ") ---");
        mostrarMaterias(lista);
    }

    private void mostrarMaterias(List<Materia> lista) {
        mostrarMaterias(lista, 0);
    }

    private void mostrarMaterias(List<Materia> lista, int primeiro) {
        if (lista.isEmpty()) {
            t.linha("  (nenhuma matéria)");
        }
        for (int i = 0; i < lista.size(); i++) {
            Materia m = lista.get(i);
            VersaoDaMateria v = m.vigente();
            t.linha(String.format("  %2d) geral %s | %-14s | %s | %s%s%s", primeiro + i + 1, v.protocoloGeral(),
                    v.identificacao(), dataHora(v.dataOficial()), resumir(v.ementa(), 50),
                    v.versao() > 1 ? "  (v" + v.versao() + ")" : "",
                    m.estado() == EstadoMateria.CANCELADA ? "  ** CANCELADA **" : ""));
        }
    }

    private Materia escolherMateria() {
        int exercicio = escolherExercicio();
        List<Materia> lista = s.materias().listar(sessao, exercicio);
        mostrarMaterias(lista);
        if (lista.isEmpty()) {
            throw new Desistencia();
        }
        return escolher(lista, "Número da matéria na lista: ");
    }

    private void verMateria() {
        mostrarMateria(escolherMateria());
    }

    private void mostrarMateria(Materia m) {
        t.linha();
        t.linha("=== " + m.vigente().identificacao() + " - situação: " + m.estado()
                + " - " + m.versoes().size() + " versão(ões) ===");
        m.canceladaEm().ifPresent(em -> t.linha("Cancelada em " + dataHora(em) + ". Motivo: "
                + m.motivoCancelamento().orElse("")));
        for (VersaoDaMateria v : m.versoes()) {
            t.linha();
            t.linha("--- Versão " + v.versao() + (v == m.vigente() ? " (vigente)" : "")
                    + " - registrada em " + dataHora(v.criadaEm()));
            if (v.versao() > 1) {
                t.linha("  Campos corrigidos: " + v.camposAlterados().stream()
                        .map(CampoCorrigivel::descricao).collect(Collectors.joining(", ")));
                t.linha("  Motivo: " + v.motivoDaCorrecao().orElse(""));
            }
            t.linha("  Identificação: " + v.identificacao() + "   protocolo geral " + v.protocoloGeral());
            t.linha("  Tipo: " + v.tipoNome());
            t.linha("  Data oficial: " + dataHora(v.dataOficial()));
            t.linha("  Autores: " + v.autores().stream().map(AutorDaVersao::nome).collect(Collectors.joining("; ")));
            t.linha("  Ementa: " + v.ementa());
            if (v.pdfOriginal().isPresent()) {
                Documento doc = s.rascunhos().documento(sessao, v.documentoOriginal()).orElseThrow();
                t.linha("  PDF original: " + v.nomeArquivoOriginal() + " (" + doc.resumo() + ")   SHA-256 "
                        + Documento.abreviar(doc.hash()) + "…");
                t.linha("    guardado em " + s.rascunhos().caminhoDoPdf(sessao, doc.hash()));
                if (v == m.vigente()) {
                    t.linha("    texto para a pesquisa: " + s.pesquisa().textoDaMateria(sessao, m.id())
                            .map(TextoDoPdf::descricao).orElse("ainda não lido (é lido na primeira pesquisa no texto)"));
                }
                if (v.documentoProtocolado() == null) {
                    t.linha("  PDF protocolado: (protocolada antes do selo; uma correção gera o PDF protocolado)");
                } else {
                    t.linha("  Entrega: " + v.formaDeEntrega().descricao());
                    if (v.selo() != null) {
                        t.linha("  Selo: " + v.selo().descricao());
                    }
                    t.linha("  " + (v.formaDeEntrega() == FormaDeEntrega.SELO ? "PDF com selo" : "Comprovante") + ": "
                            + s.rascunhos().caminhoDoPdf(sessao, v.documentoProtocolado()));
                }
            } else {
                t.linha("  PDF original: (protocolada sem PDF, antes do módulo de PDF)");
            }
        }
        t.linha();
        mostrarCopia(m.id(), "");
        if (sessao.papel().gestor()) {
            t.linha();
            t.linha("Auditoria desta matéria:");
            auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA, m.id()));
        }
    }

    private void corrigir() {
        exigir(Permissao.CORRIGIR);
        Materia m = escolherMateria();
        VersaoDaMateria v = m.vigente();
        int exercicio = v.exercicio();
        t.linha();
        t.linha("--- CORRIGIR " + v.identificacao() + " ---");
        t.linha("(Enter mantém o valor atual; digite - para desistir)");
        String motivo = ler("Motivo da correção (obrigatório): ");
        Correcao.Builder c = Correcao.motivo(motivo);

        String ementa = ler("Ementa [" + resumir(v.ementa(), 60) + "]: ");
        if (!ementa.isEmpty()) {
            c.ementa(ementa);
        }

        List<TipoDeMateria> tipos = s.tipos().listar(sessao, false);
        mostrarTipos(tipos);
        String respTipo = ler("Tipo [" + v.tipoNome() + "]: ");
        boolean trocouTipo = false;
        if (!respTipo.isEmpty()) {
            TipoDeMateria tipo = item(tipos, respTipo);
            if (!tipo.id().equals(v.tipoId())) {
                c.tipo(tipo.id());
                trocouTipo = true;
                t.linha("  (o novo tipo recebe o próximo número automático, a menos que você informe um abaixo)");
            }
        }

        Integer numMateria = lerInteiroOpcional("Número da matéria" + (trocouTipo ? " no novo tipo [automático]: "
                : " [" + v.numeroMateria() + "]: "));
        if (numMateria != null) {
            c.numeroMateria(numMateria);
        }
        Integer numGeral = lerInteiroOpcional("Número do protocolo geral [" + v.numeroGeral() + "]: ");
        if (numGeral != null) {
            c.numeroGeral(numGeral);
        }

        t.linha("Autores atuais: " + v.autores().stream().map(AutorDaVersao::nome).collect(Collectors.joining("; ")));
        List<Autor> autores = s.autores().listar(sessao, exercicio, true);
        mostrarAutores(autores);
        String respAutores = ler("Novos autores (números separados por vírgula) [manter]: ");
        if (!respAutores.isEmpty()) {
            c.autores(escolherVarios(autores, respAutores).stream().map(Autor::id).toList());
        }

        Instant data = lerDataOpcional("Data oficial (dd/mm/aaaa hh:mm) [" + dataHora(v.dataOficial()) + "]: ");
        if (data != null) {
            c.dataOficial(data);
        }

        String atualPdf = v.pdfOriginal().isPresent() ? v.nomeArquivoOriginal() : "sem PDF";
        String respPdf = ler("Substituir o PDF original: caminho do novo arquivo [manter " + atualPdf + "]: ");
        if (!respPdf.isBlank()) {
            c.pdfOriginal(caminho(respPdf));
        } else if (v.pdfOriginal().isPresent() && RecepcaoDePdf.impedimento(
                s.rascunhos().documento(sessao, v.documentoOriginal()).orElseThrow()).isEmpty()) {
            ConfiguracaoDoSelo atual = v.selo() != null ? v.selo() : ConfiguracaoDoSelo.PADRAO;
            t.linha("Selo atual: " + (v.selo() != null ? atual.descricao()
                    : v.documentoProtocolado() == null ? "nenhum (protocolada antes do selo)"
                    : "nenhum (entregue com comprovante; o selo será validado contra as assinaturas)"));
            if (t.perguntar("Corrigir o selo (modelo ou posição)? (S/N): ").equalsIgnoreCase("s")) {
                int paginas = s.rascunhos().documento(sessao, v.documentoOriginal()).orElseThrow().paginas();
                c.selo(lerSelo(atual, paginas));
            }
        }

        String senha = t.perguntarSenha("Confirme com a sua senha: ");
        Materia corrigida;
        SobreposicaoDoSelo sobreposicao = null;
        while (true) {
            try {
                corrigida = s.materias().corrigir(sessao, senha, m.id(), c.montar(), sobreposicao);
                break;
            } catch (SemelhancasAConfirmar e) { // conferido antes da senha: pode repetir com ela
                Set<String> conferidas = conferirSemelhancas(e);
                if (conferidas == null) {
                    throw new Desistencia();
                }
                c.semelhancasConfirmadas(conferidas);
            } catch (SobreposicaoAConfirmar e) {
                t.linha("ATENÇÃO: " + e.getMessage());
                if (!confirmar()) {
                    throw new Desistencia();
                }
                sobreposicao = e.sobreposicao();
            }
        }
        VersaoDaMateria nova = corrigida.vigente();
        t.linha("Corrigida. Versão " + nova.versao() + ": " + nova.identificacao() + "   protocolo geral "
                + nova.protocoloGeral() + ". Campos: " + nova.camposAlterados().stream()
                        .map(CampoCorrigivel::descricao).collect(Collectors.joining(", ")));
        mostrarCopia(corrigida.id(), "");
    }

    private void cancelar() {
        exigir(Permissao.CANCELAR);
        Materia m = escolherMateria();
        t.linha("Cancelar " + m.vigente().identificacao() + " libera os dois números: o próximo protocolo usa o menor livre.");
        t.linha("O cancelamento é definitivo.");
        String motivo = ler("Motivo do cancelamento (obrigatório; - desiste): ");
        if (!confirmar()) {
            throw new Desistencia();
        }
        String senha = t.perguntarSenha("Confirme com a sua senha: ");
        s.materias().cancelar(sessao, senha, m.id(), motivo);
        t.linha("Cancelada.");
        mostrarCopia(m.id(), "");
    }

    // ------------------------------------------------------------------ pasta externa

    /** Situação da cópia externa da matéria e os caminhos dos arquivos gravados. */
    private void mostrarCopia(String materiaId, String recuo) {
        var c = s.copiaExterna().consultar(sessao, materiaId);
        if (c.situacao().isEmpty()) {
            t.linha(recuo + "Cópia externa: (ainda não processada)");
            return;
        }
        SituacaoDaCopia sc = c.situacao().get();
        t.linha(recuo + "Cópia externa: " + sc.estado().descricao()
                + sc.detalheOpcional().map(d -> " - " + d).orElse(""));
        for (Path p : c.arquivos()) {
            t.linha(recuo + "  " + p);
        }
    }

    private void menuPastaExterna() {
        while (true) {
            t.linha();
            t.linha("--- PASTA EXTERNA ---");
            t.linha("Só a versão vigente de cada matéria; o sistema nunca sobrescreve nem apaga arquivo que não gravou.");
            Optional<Path> pasta = s.copiaExterna().pasta(sessao);
            t.linha("Pasta: " + pasta.map(Path::toString).orElse("(não configurada; nenhuma cópia é gravada até ser escolhida)"));
            List<SituacaoDaCopia> problemas = s.copiaExterna().comProblema(sessao);
            if (pasta.isEmpty()) {
                // nada a listar: todas ficam pendentes até a escolha da pasta
            } else if (problemas.isEmpty()) {
                t.linha("Todas as cópias estão em dia.");
            } else {
                t.linha("Precisam de atenção:");
                for (int i = 0; i < problemas.size(); i++) {
                    SituacaoDaCopia p = problemas.get(i);
                    String id = s.materias().buscar(sessao, p.materiaId()).map(m -> m.vigente().identificacao()
                            + (m.estado() == EstadoMateria.CANCELADA ? " (cancelada)" : "")).orElse(p.materiaId());
                    t.linha(String.format("  %2d) %-14s %s%s", i + 1, id, p.estado().descricao(),
                            p.detalheOpcional().map(d -> " - " + d).orElse("")));
                }
            }
            if (sessao.papel().gestor()) {
                t.linha(" C  Escolher a pasta");
            }
            t.linha(" V  Verificar a pasta (grava o que falta e aponta conflitos)");
            t.linha(" R  Restaurar a cópia de uma matéria em conflito");
            t.linha(" 0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            switch (op) {
                case "0", "" -> {
                    return;
                }
                case "c" -> tentar(() -> {
                    Path p = caminhoDePasta(ler("Caminho completo da pasta (ela deve existir): "));
                    var r = s.copiaExterna().configurarPasta(sessao, p);
                    t.linha("Pasta configurada. Em dia: " + r.emDia() + "; precisam de atenção: "
                            + r.comProblema().size() + ".");
                });
                case "v" -> tentar(() -> {
                    var r = s.copiaExterna().verificar(sessao);
                    t.linha("Verificação concluída. Em dia: " + r.emDia() + "; precisam de atenção: "
                            + r.comProblema().size() + ".");
                });
                case "r" -> tentar(() -> {
                    if (problemas.isEmpty()) {
                        t.linha("Nenhuma cópia em conflito.");
                        return;
                    }
                    SituacaoDaCopia p = escolher(problemas, "Número na lista acima: ");
                    t.linha("O arquivo diferente será renomeado para \"(arquivo anterior)\" (nada é apagado)"
                            + " e a cópia certa será gravada.");
                    if (!confirmar()) {
                        throw new Desistencia();
                    }
                    SituacaoDaCopia r = s.copiaExterna().restaurar(sessao, p.materiaId());
                    t.linha("Cópia externa: " + r.estado().descricao() + r.detalheOpcional().map(d -> " - " + d).orElse(""));
                });
                default -> t.linha("Opção inválida.");
            }
        }
    }

    private Path caminhoDePasta(String resposta) {
        String r = resposta.strip();
        if (r.length() >= 2 && (r.startsWith("\"") && r.endsWith("\"") || r.startsWith("'") && r.endsWith("'"))) {
            r = r.substring(1, r.length() - 1);
        }
        if (r.isEmpty()) {
            throw new Desistencia();
        }
        try {
            return Path.of(r);
        } catch (InvalidPathException e) {
            throw new ErroDeDominio("caminho inválido: " + r);
        }
    }

    // ------------------------------------------------------------------ backup e restauração

    private void avisosDeBackup() {
        try {
            for (String a : s.backup().situacao(sessao).alertas()) {
                t.linha("AVISO DE BACKUP: " + a + " (opção 14)");
            }
            if (s.backup().restauracaoAgendada()) {
                t.linha("AVISO: há uma restauração de backup agendada; ela será aplicada ao fechar e abrir o console.");
            }
        } catch (ErroDeDominio e) {
            // sem acesso à situação: nada a avisar
        }
    }

    private void menuBackup() {
        while (true) {
            t.linha();
            t.linha("--- BACKUP E RESTAURAÇÃO ---");
            ServicoDeBackup.Situacao st = s.backup().situacao(sessao);
            t.linha("Pasta de backup: " + st.pasta().map(Path::toString).orElse("(não configurada)"));
            t.linha("Senha do backup: " + st.senhaDefinidaEm().map(i -> "definida em " + dataHora(i))
                    .orElse("NÃO DEFINIDA (nenhum backup é feito sem ela)"));
            t.linha("Último backup concluído neste banco: " + st.ultimoConcluido().map(r -> dataHora(r.concluidoEm()) + " ("
                    + r.tipo().descricao() + ", " + ServicoDeBackup.tamanho(r.tamanho()) + ")").orElse("nenhum"));
            st.ultimoNaPasta().ifPresent(i -> t.linha("Backup mais recente na pasta: " + dataHora(i)));
            if (st.pasta().isPresent()) {
                t.linha("Backup automático devido hoje: " + st.devido().map(TipoDeBackup::descricao).orElse("nenhum (já feito)"));
            }
            st.alertas().forEach(a -> t.linha("  ! " + a));
            boolean agendada = s.backup().restauracaoAgendada();
            if (agendada) {
                t.linha("  ! há uma restauração agendada para a próxima abertura");
            }
            t.linha("Regra: " + st.politica().descricao() + ".");
            t.linha(" P  Escolher a pasta de backup (de preferência num pendrive, HD externo ou outro computador)");
            t.linha(" G  Mudar a regra (intervalo entre completos e quanto tempo guardar)");
            t.linha(" S  " + (st.senhaDefinidaEm().isPresent() ? "Trocar" : "Definir") + " a senha do backup (criptografia)");
            t.linha(" F  Fazer backup agora");
            t.linha(" L  Listar os backups da pasta");
            t.linha(" V  Verificar todos os backups agora (lê cada arquivo por inteiro; também é feito sozinho a cada "
                    + ServicoDeBackup.DIAS_ENTRE_VERIFICACOES + " dias)");
            t.linha(" H  Histórico de execuções");
            t.linha(" C  Cópias preventivas do banco (antes de atualizar e de restaurar)");
            t.linha(" R  Restaurar um backup");
            t.linha(" D  Abrir backups protegidos por outra senha (de outro computador ou de antes de uma troca)");
            if (agendada) {
                t.linha(" X  Cancelar a restauração agendada");
            }
            t.linha(" 0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            switch (op) {
                case "0", "" -> {
                    return;
                }
                case "p" -> tentar(() -> {
                    Path p = caminhoDePasta(ler("Caminho completo da pasta (ela deve existir): "));
                    boolean mesma = s.backup().configurarPasta(sessao, p);
                    t.linha("Pasta configurada. Os backups ficam na subpasta " + CopiasDeSeguranca.SUBPASTA + ".");
                    if (mesma) {
                        t.linha("ATENÇÃO: a pasta fica no mesmo disco dos dados. Se o disco falhar, perdem-se os dados"
                                + " e os backups juntos. Prefira um disco externo ou outro computador.");
                    }
                });
                case "s" -> tentar(this::definirSenhaDoBackup);
                case "g" -> tentar(() -> mudarRegraDeBackup(st.politica()));
                case "d" -> tentar(() -> {
                    String resposta = ler("Pasta dos backups [Enter = a pasta configurada]: ");
                    Path pasta = resposta.isBlank() ? null : caminhoDePasta(resposta);
                    int n = s.backup().desbloquear(sessao, pasta, t.perguntarSenha("Senha do backup: "));
                    t.linha(n + " backup(s) aberto(s); a chave fica guardada neste computador.");
                });
                case "f" -> tentar(() -> {
                    String tipo = ler("Tipo: C = completo, I = incremental [I]: ").toLowerCase();
                    TipoDeBackup tb = tipo.equals("c") ? TipoDeBackup.COMPLETO : TipoDeBackup.INCREMENTAL;
                    t.linha("Fazendo o backup...");
                    mostrarBackup(s.backup().executarAgora(sessao, tb));
                });
                case "l" -> tentar(() -> listarBackups(s.backup().listar(sessao, null)));
                case "v" -> tentar(() -> {
                    t.linha("Verificando...");
                    var v = s.backup().verificar(sessao);
                    if (v.isEmpty()) {
                        t.linha("Nenhum backup na pasta.");
                    }
                    for (var x : v) {
                        t.linha((x.integro() ? "  OK      " : "  PROBLEMA ") + x.arquivo().getFileName()
                                + (x.integro() ? "" : " - " + x.problema()));
                    }
                });
                case "h" -> tentar(() -> {
                    for (RegistroDeBackup r : s.backup().historico(sessao, 20)) {
                        t.linha(String.format("  %s  %-11s %-9s %s%s", dataHora(r.concluidoEm()), r.tipo().descricao(),
                                r.concluido() ? "concluído" : "FALHOU",
                                r.concluido() ? r.arquivo() + " (" + ServicoDeBackup.tamanho(r.tamanho()) + ", "
                                        + r.documentos() + " PDFs)" : r.mensagem(),
                                " - " + r.solicitante().orElse("automático")));
                    }
                });
                case "c" -> tentar(() -> {
                    var lista = s.backup().copiasPreventivas(sessao);
                    if (lista.isEmpty()) {
                        t.linha("Nenhuma cópia preventiva guardada.");
                    }
                    for (var c : lista) {
                        t.linha(String.format("  %s  %-21s %9s  %s", dataHora(c.feitaEm()), c.descricao(),
                                ServicoDeBackup.tamanho(c.tamanho()), c.caminho()));
                    }
                    t.linha("Ficam " + ServicoDeBackup.DIAS_DAS_COPIAS_PREVENTIVAS + " dias; a mais recente de cada tipo"
                            + " e as que ainda não têm backup feito depois delas nunca são apagadas.");
                });
                case "r" -> tentar(this::restaurar);
                case "x" -> tentar(() -> {
                    s.backup().cancelarRestauracao(sessao);
                    t.linha("Restauração cancelada; os dados em uso continuam os mesmos.");
                });
                default -> t.linha("Opção inválida.");
            }
            if (reiniciar) {
                return;
            }
        }
    }

    private void mudarRegraDeBackup(PoliticaDeBackup atual) {
        t.linha();
        t.linha("Regra atual: " + atual.descricao() + ".");
        t.linha("Padrão aprovado: " + PoliticaDeBackup.PADRAO.descricao() + ".");
        int completos = lerInteiro("Dias entre backups completos (1 = completo todo dia) [" + atual.diasEntreCompletos() + "]: ",
                atual.diasEntreCompletos());
        int dias = lerInteiro("Guardar todos os backups dos últimos quantos dias [" + atual.diasDeRetencao() + "]: ",
                atual.diasDeRetencao());
        int meses = lerInteiro("Guardar o último completo de cada mês por quantos meses (0 = não guardar) ["
                + atual.mesesDeRetencao() + "]: ", atual.mesesDeRetencao());
        PoliticaDeBackup nova = new PoliticaDeBackup(completos, dias, meses);
        t.linha("Nova regra: " + nova.descricao() + ".");
        List<Path> apagaria = s.backup().previaDaRetencao(sessao, nova);
        if (apagaria.isEmpty()) {
            t.linha("Com ela, nenhum backup que já está na pasta seria apagado agora.");
        } else {
            t.linha("ATENÇÃO: com ela, " + apagaria.size() + " backup(s) da pasta serão apagados depois do próximo backup:");
            apagaria.forEach(p -> t.linha("   " + p.getFileName()));
        }
        if (!confirmar()) {
            throw new Desistencia();
        }
        s.backup().configurarPolitica(sessao, nova);
        t.linha("Regra de backup alterada. Vale a partir do próximo backup.");
    }

    private int lerInteiro(String pergunta, int padrao) {
        String r = ler(pergunta).trim();
        if (r.isEmpty()) {
            return padrao;
        }
        try {
            return Integer.parseInt(r);
        } catch (NumberFormatException e) {
            throw new ErroDeDominio("informe um número inteiro: " + r);
        }
    }

    private void definirSenhaDoBackup() {
        t.linha();
        t.linha("A senha do backup protege as cópias que saem deste computador (pendrive, HD externo, rede).");
        t.linha("Use pelo menos " + ServicoDeBackup.MINIMO_DA_SENHA + " caracteres; uma frase longa é mais fácil de lembrar.");
        t.linha("ESCREVA A SENHA EM PAPEL E GUARDE EM LUGAR SEGURO, longe do computador.");
        t.linha("Se o computador for perdido e ninguém souber a senha, os backups NÃO abrem: não há recuperação.");
        t.linha("Neste computador, os backups já feitos continuam abrindo mesmo depois de uma troca de senha.");
        String nova = t.perguntarSenha("Nova senha do backup: ");
        String confirmacao = t.perguntarSenha("Repita a senha do backup: ");
        String minha = t.perguntarSenha("Confirme com a SUA senha de entrada: ");
        s.backup().definirSenhaDoBackup(sessao, minha, nova, confirmacao);
        t.linha("Senha do backup definida. Os próximos backups serão cifrados com ela"
                + " (depois de uma troca, o próximo é completo).");
    }

    /** Oferece a senha do backup para abrir os backups trancados da listagem; devolve a listagem atualizada. */
    private CopiasDeSeguranca.Listagem oferecerSenha(CopiasDeSeguranca.Listagem l,
            java.util.function.Function<String, Integer> desbloquear,
            java.util.function.Supplier<CopiasDeSeguranca.Listagem> listar) {
        while (!l.trancados().isEmpty()) {
            t.linha(l.trancados().size() + " backup(s) protegido(s) por uma senha que este computador não conhece.");
            String senha = t.perguntarSenha("Senha do backup para abri-los [Enter = seguir sem eles]: ");
            if (senha.isEmpty()) {
                break;
            }
            try {
                t.linha(desbloquear.apply(senha) + " backup(s) aberto(s).");
                l = listar.get();
            } catch (ErroDeDominio e) {
                t.linha("Não abriu: " + e.getMessage());
            }
        }
        return l;
    }

    private void mostrarBackup(ServicoDeBackup.Resultado r) {
        ManifestoDeBackup m = r.manifesto();
        t.linha("Backup " + m.tipo().descricao() + " gravado e conferido: " + r.arquivo());
        t.linha("  " + ServicoDeBackup.tamanho(r.tamanho()) + "; PDFs neste arquivo: " + m.contidosAqui().size()
                + " de " + m.documentos().size() + (m.baseId() == null ? "" : " (os demais estão no último completo)"));
        if (!r.removidos().isEmpty()) {
            t.linha("  Retenção: " + r.removidos().size() + " backup(s) antigo(s) apagado(s).");
        }
        r.avisos().forEach(a -> t.linha("  ATENÇÃO: " + a));
    }

    private List<CopiasDeSeguranca.BackupEncontrado> listarBackups(CopiasDeSeguranca.Listagem l) {
        List<CopiasDeSeguranca.BackupEncontrado> lista = new ArrayList<>(l.backups());
        Collections.reverse(lista); // mais recentes primeiro
        if (lista.isEmpty()) {
            t.linha("Nenhum backup encontrado.");
        }
        for (int i = 0; i < lista.size(); i++) {
            ManifestoDeBackup m = lista.get(i).manifesto();
            t.linha(String.format("  %2d) %s  %-11s %9s  %d PDFs  %s%s", i + 1, dataHora(m.criadoEm()), m.tipo().descricao(),
                    ServicoDeBackup.tamanho(lista.get(i).tamanhoDoArquivo()), m.documentos().size(),
                    lista.get(i).arquivo().getFileName(), lista.get(i).cifrado() ? "" : "  (antigo, sem criptografia)"));
        }
        l.ilegiveis().forEach(x -> t.linha("   ilegível: " + x.arquivo().getFileName() + " - " + x.problema()));
        l.trancados().forEach(x -> t.linha("   protegido por outra senha: " + x.arquivo().getFileName()));
        return lista;
    }

    private void restaurar() {
        String resposta = ler("Pasta dos backups [Enter = a pasta configurada]: ");
        Path pasta = resposta.isBlank() ? null : caminhoDePasta(resposta);
        var l = s.backup().listar(sessao, pasta);
        l = oferecerSenha(l, senha -> s.backup().desbloquear(sessao, pasta, senha), () -> s.backup().listar(sessao, pasta));
        var lista = listarBackups(l);
        var escolhido = escolher(lista, "Número do backup a restaurar: ");
        if (!avisarRestauracao(escolhido.manifesto())) {
            throw new Desistencia();
        }
        String senha = t.perguntarSenha("Confirme com a sua senha: ");
        t.linha("Conferindo o backup e preparando a restauração...");
        var p = s.backup().prepararRestauracao(sessao, senha, pasta, escolhido.manifesto().id());
        concluirPreparacao(p);
    }

    private boolean avisarRestauracao(ManifestoDeBackup m) {
        t.linha();
        t.linha("ATENÇÃO: o sistema voltará a " + dataHora(m.criadoEm()) + ".");
        t.linha("Tudo o que foi feito depois disso deixa de constar: protocolos, correções, cancelamentos,");
        t.linha("cadastros, usuários e senhas. Os números protocolados depois dessa data ficam livres de novo;");
        t.linha("confira os documentos físicos e a pasta externa antes de protocolar outra vez.");
        t.linha("O banco atual não é apagado: fica guardado na pasta \"antes-da-restauracao\" dos dados.");
        return ler("Para continuar, digite RESTAURAR: ").equals("RESTAURAR");
    }

    private void concluirPreparacao(ServicoDeBackup.Preparacao p) {
        t.linha("Backup conferido. PDFs recolocados na guarda interna: " + p.pdfsRecuperados() + ".");
        t.linha("A troca do banco é feita ao reabrir. O console vai fechar o acesso atual e reabrir agora.");
        reiniciar = true;
    }

    /** Restauração antes de criar as contas, para recuperar os dados num computador novo. */
    private void restaurarEmInstalacaoNova() {
        Path pasta = caminhoDePasta(ler("Caminho completo da pasta onde estão os backups: "));
        var l = oferecerSenha(s.backup().listarParaInstalacaoNova(pasta),
                senha -> s.backup().desbloquearEmInstalacaoNova(pasta, senha),
                () -> s.backup().listarParaInstalacaoNova(pasta));
        var lista = listarBackups(l);
        var escolhido = escolher(lista, "Número do backup a restaurar: ");
        t.linha("Os dados (com usuários e senhas) serão os do backup de " + dataHora(escolhido.manifesto().criadoEm()) + ".");
        if (!confirmar()) {
            throw new Desistencia();
        }
        t.linha("Conferindo o backup e preparando a restauração...");
        concluirPreparacao(s.backup().prepararRestauracaoEmInstalacaoNova(pasta, escolhido.manifesto().id()));
        t.linha("Depois de entrar, defina a senha do backup neste computador (opção 14, S): sem ela, nenhum backup é feito.");
    }

    // ------------------------------------------------------------------ pesquisa e relatórios

    private void menuPesquisa() {
        exigir(Permissao.CONSULTAR);
        while (true) {
            t.linha();
            t.linha("--- PESQUISA E RELATÓRIOS --- (todos os exercícios; rascunhos não entram)");
            t.linha(" R  Pesquisa rápida: número do protocolo geral (45 ou 45/2026), sigla e número (PL 12/2026) ou palavras");
            t.linha(" A  Pesquisa avançada (filtros combinados)");
            t.linha(" T  Pesquisa no texto dos PDFs (o conteúdo do documento, não só a ementa)");
            t.linha(" E  Exportar relatório (livro geral, canceladas, por tipo, por autor, produção mensal, resultado, correções, números escolhidos, auditoria)");
            t.linha(" S  Ementas semelhantes: comparar uma ementa com as do exercício atual");
            if (sessao.papel().gestor()) {
                t.linha(" L  Nota mínima do alerta de ementas semelhantes (hoje " + s.semelhanca().limiar(sessao) + ")");
            }
            t.linha(" 0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            switch (op) {
                case "0", "" -> {
                    return;
                }
                case "r" -> tentar(() -> resultado(s.pesquisa().rapida(sessao, ler("Pesquisar: "))));
                case "t" -> tentar(() -> {
                    prepararTextos();
                    resultado(new FiltroDeMaterias.Construtor().situacao(SituacaoNaPesquisa.TODAS)
                            .textoIntegral(ler("Palavras no texto do PDF: ")).ordem(OrdemDaPesquisa.RELEVANCIA).montar());
                });
                case "a" -> tentar(() -> resultado(lerFiltro(ultimoFiltro == null
                        ? FiltroDeMaterias.doExercicio(s.materias().exercicioAtual()) : ultimoFiltro)));
                case "e" -> tentar(this::exportarRelatorio);
                case "s" -> tentar(() -> mostrarAnalise(s.semelhanca().analisar(sessao, ler("Ementa: "), null)));
                case "l" -> tentar(() -> {
                    t.linha("Nota de 0 a 100 a partir da qual a ementa é apontada como semelhante. Menor = mais alertas.");
                    t.linha("A sugestão inicial (75) ainda não foi calibrada com ementas reais.");
                    int atual = s.semelhanca().limiar(sessao);
                    int n = lerInteiro("Nova nota mínima (" + ServicoDeSemelhanca.LIMIAR_MINIMO + " a "
                            + ServicoDeSemelhanca.LIMIAR_MAXIMO + ") [" + atual + "]: ", atual);
                    s.semelhanca().configurarLimiar(sessao, n);
                    t.linha("Nota mínima alterada para " + n + ".");
                });
                default -> t.linha("Opção inválida.");
            }
        }
    }

    /** Lê o texto dos PDFs que ainda aguardam e mostra o que a pesquisa documental alcança. */
    private void prepararTextos() {
        ServicoDePesquisa.SituacaoDosTextos st = s.pesquisa().situacaoDosTextos(sessao);
        if (st.pendentes() > 0) {
            t.linha("Lendo o texto de " + st.pendentes() + " PDF(s) guardados antes desta função (só na primeira vez)...");
            while (s.pesquisa().lerPendentes(sessao, 50) > 0) {
                t.linha("  ...");
            }
            st = s.pesquisa().situacaoDosTextos(sessao);
        }
        if (st.aguardandoOcr() > 0) {
            if (st.ocrIndisponivel().isPresent()) {
                t.linha(st.aguardandoOcr() + " PDF(s) digitalizado(s) aguardam OCR, mas o OCR está indisponível: "
                        + st.ocrIndisponivel().get() + ".");
            } else if (t.perguntar(st.aguardandoOcr() + " PDF(s) digitalizado(s) aguardam o OCR (reconhecimento do texto"
                    + " da imagem, feito neste computador; leva alguns segundos por página). Fazer agora? (S/N): ")
                    .equalsIgnoreCase("s")) {
                int[] feitos = {0};
                int total = st.aguardandoOcr();
                while (s.pesquisa().fazerOcr(sessao, 5, x -> t.linha("  OCR " + (++feitos[0]) + " de " + total + ": "
                        + x.descricao())) > 0) {
                    // segue até não restar nenhum
                }
                st = s.pesquisa().situacaoDosTextos(sessao);
            }
        }
        int digitalizadas = st.materias(TextoDoPdf.Situacao.SEM_TEXTO);
        int parciais = st.materias(TextoDoPdf.Situacao.PARCIAL);
        int falhas = st.materias(TextoDoPdf.Situacao.FALHOU);
        t.linha("Matérias protocoladas com texto pesquisável: " + st.materias(TextoDoPdf.Situacao.COM_TEXTO)
                + (parciais > 0 ? "; com páginas digitalizadas: " + parciais : "")
                + (digitalizadas > 0 ? "; digitalizadas, sem texto: " + digitalizadas : "")
                + (falhas > 0 ? "; leitura falhou: " + falhas : "") + ".");
        t.linha("(palavras sem diferenciar acentos e maiúsculas; o começo da palavra basta; todas precisam aparecer)");
    }

    private void mostrarAnalise(ServicoDeSemelhanca.Analise a) {
        t.linha("Comparada com " + a.comparadas() + (a.comparadas() == 1 ? " ementa" : " ementas")
                + " do exercício (" + String.join(" e ", a.metodos()) + "; nota mínima " + a.limiar() + ").");
        if (a.semelhancas().isEmpty()) {
            t.linha("Nenhuma ementa semelhante.");
        } else {
            mostrarSemelhancas(a.semelhancas());
        }
        if (a.comparouLeis()) {
            t.linha("Comparada também com " + a.leisComparadas() + (a.leisComparadas() == 1 ? " lei" : " leis")
                    + " do acervo.");
            if (a.leis().isEmpty()) {
                t.linha("Nenhuma lei semelhante.");
            } else {
                mostrarLeisSemelhantes(a.leis());
            }
        }
    }

    private void mostrarLeisSemelhantes(List<LeiSemelhante> lista) {
        t.linha("  LEIS DO ACERVO (não são matérias protocoladas):");
        for (LeiSemelhante x : lista) {
            t.linha(String.format("  %3d  %s - %s (%s; fonte: %s)", x.nota(), x.identificacao(), x.situacao(),
                    x.jurisdicao(), x.fonte()));
            t.linha("       " + x.ementa());
            if (!x.emComum().isEmpty()) {
                t.linha("       em comum: " + String.join(", ", x.emComum()));
            }
        }
        t.linha("  (lei semelhante não significa que o projeto seja repetido; a análise é sua)");
    }

    private void mostrarSemelhancas(List<Semelhanca> lista) {
        for (Semelhanca x : lista) {
            t.linha(String.format("  %3d  %s (protocolo geral %s, %s)", x.nota(), x.identificacao(), x.protocoloGeral(),
                    x.tipo()));
            t.linha("       " + x.ementa());
            if (x.notasPorMetodo().size() > 1) {
                t.linha("       notas: " + x.notasPorMetodo().entrySet().stream()
                        .map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", ")));
            }
            if (!x.emComum().isEmpty()) {
                t.linha("       em comum: " + String.join(", ", x.emComum()));
            }
        }
        t.linha("  (a nota vai de 0 a 100 e não é probabilidade; a decisão é sua)");
    }

    /** Mostra os autores do ano novo sugeridos e, confirmados, grava-os no rascunho (§2, §3). */
    private Rascunho trocarAutores(Rascunho r, AutoresDeOutroExercicio e) {
        t.linha();
        t.linha("Os autores são cadastrados por ano e este protocolo é de " + e.exercicio() + ":");
        for (AutoresDeOutroExercicio.Troca tr : e.trocas()) {
            if (tr.exercicioDoAutor() == e.exercicio()) {
                t.linha("  " + tr.nome() + " (já é de " + e.exercicio() + ")");
            } else {
                t.linha("  " + tr.nome() + " (" + tr.exercicioDoAutor() + ") -> "
                        + tr.sugeridoNome().map(n -> n + " (" + e.exercicio() + ")")
                                .orElse("não há autor com esse nome em " + e.exercicio()));
            }
        }
        Optional<List<String>> ids = e.autoresSugeridos();
        if (ids.isEmpty()) {
            t.linha("Cadastre ou copie os autores para " + e.exercicio() + " (menu de autores) e escolha-os no rascunho.");
            return null;
        }
        t.linha("Trocar pelos autores de " + e.exercicio() + " indicados acima?");
        if (!confirmar()) {
            return null;
        }
        Rascunho[] novo = new Rascunho[1];
        if (!tentar(() -> novo[0] = s.rascunhos().salvar(sessao, r.id(), r.tipoId().orElse(null),
                r.ementa().orElse(null), ids.get()))) {
            return null;
        }
        t.linha("Autores do rascunho trocados.");
        return novo[0];
    }

    /** Mostra o alerta e pergunta se a pessoa segue. Devolve os ids conferidos, ou null se desistir. */
    private Set<String> conferirSemelhancas(SemelhancasAConfirmar e) {
        t.linha();
        t.linha("ATENÇÃO: " + e.getMessage() + ".");
        if (!e.semelhancas().isEmpty()) {
            mostrarSemelhancas(e.semelhancas());
        }
        if (!e.leis().isEmpty()) {
            mostrarLeisSemelhantes(e.leis());
        }
        if (!t.perguntar("Você conferiu e quer seguir mesmo assim? (S/N): ").equalsIgnoreCase("s")) {
            return null;
        }
        Set<String> ids = new java.util.HashSet<>();
        e.semelhancas().forEach(x -> ids.add(x.materiaId()));
        e.leis().forEach(x -> ids.add(x.leiId()));
        return ids;
    }

    private void resultado(FiltroDeMaterias filtro) {
        ultimoFiltro = filtro;
        int pagina = 1;
        while (true) {
            ServicoDePesquisa.Pagina p = s.pesquisa().pesquisar(sessao, filtro, pagina, ServicoDePesquisa.TAMANHO_PADRAO);
            t.linha();
            t.linha(p.total() + (p.total() == 1 ? " matéria encontrada" : " matérias encontradas")
                    + (p.total() > 0 ? " - página " + p.pagina() + " de " + p.paginas() : "")
                    + " - ordem: " + filtro.ordem().descricao());
            mostrarMaterias(p.materias(), (pagina - 1) * p.tamanho());
            if (!p.trechos().isEmpty()) {
                t.linha("Trechos do texto dos PDFs:");
                for (int i = 0; i < p.materias().size(); i++) {
                    int n = (pagina - 1) * p.tamanho() + i + 1;
                    p.trecho(p.materias().get(i).id()).ifPresent(tr -> t.linha(String.format("  %2d) %s", n, tr)));
                }
            }
            List<String> opcoes = new ArrayList<>();
            if (!p.materias().isEmpty()) {
                opcoes.add("número = ver a matéria");
            }
            if (pagina < p.paginas()) {
                opcoes.add("P = próxima página");
            }
            if (pagina > 1) {
                opcoes.add("V = página anterior");
            }
            opcoes.add("X = exportar este resultado");
            opcoes.add("0 = voltar");
            String op = t.perguntar(String.join("   ", opcoes) + ": ").toLowerCase();
            switch (op) {
                case "0", "" -> {
                    return;
                }
                case "p" -> pagina = Math.min(pagina + 1, p.paginas());
                case "v" -> pagina = Math.max(1, pagina - 1);
                case "x" -> tentar(() -> exportar(TipoDeRelatorio.RESULTADO_DA_PESQUISA, filtro));
                default -> tentar(() -> {
                    int n;
                    try {
                        n = Integer.parseInt(op) - (p.pagina() - 1) * p.tamanho();
                    } catch (NumberFormatException e) {
                        t.linha("Opção inválida.");
                        return;
                    }
                    if (n < 1 || n > p.materias().size()) {
                        t.linha("Número fora desta página.");
                        return;
                    }
                    mostrarMateria(p.materias().get(n - 1));
                });
            }
        }
    }

    /** Pergunta os filtros um a um; Enter mantém o valor mostrado entre colchetes. */
    private FiltroDeMaterias lerFiltro(FiltroDeMaterias a) {
        t.linha("(Enter mantém o valor entre colchetes; \".\" limpa o filtro; - desiste)");
        FiltroDeMaterias.Construtor f = a.alterar();
        String ex = ler("Exercício [" + (a.exercicio() == null ? "todos" : a.exercicio()) + "]: ");
        Integer exercicio = ex.isEmpty() ? a.exercicio() : ex.equals(".") ? null : inteiro(ex);
        f.exercicio(exercicio);
        int[] g = lerIntervalo("Protocolo geral (n ou n-m)", a.geralDe(), a.geralAte());
        f.geral(g == null ? null : nulo(g[0]), g == null ? null : nulo(g[1]));
        int[] m = lerIntervalo("Número da matéria (n ou n-m)", a.materiaDe(), a.materiaAte());
        f.materia(m == null ? null : nulo(m[0]), m == null ? null : nulo(m[1]));

        List<TipoDeMateria> tipos = s.tipos().listar(sessao, true);
        for (int i = 0; i < tipos.size(); i++) {
            t.linha("   " + (i + 1) + ") " + tipos.get(i).nome() + tipos.get(i).sigla().map(x -> " [" + x + "]").orElse("")
                    + (a.tipoIds().contains(tipos.get(i).id()) ? "  [marcado]" : ""));
        }
        String rt = ler("Tipos (números separados por vírgula) [" + (a.tipoIds().isEmpty() ? "todos" : "marcados") + "]: ");
        if (rt.equals(".")) {
            f.tipos(Set.of());
        } else if (!rt.isEmpty()) {
            f.tipos(escolherVarios(tipos, rt).stream().map(TipoDeMateria::id).collect(Collectors.toSet()));
        }
        if (exercicio == null) {
            f.autores(Set.of());
            t.linha("(Autores: escolha um exercício para filtrar por autor, ou procure o nome nas palavras.)");
        } else {
            List<Autor> autores = s.autores().listar(sessao, exercicio, true);
            for (int i = 0; i < autores.size(); i++) {
                t.linha("   " + (i + 1) + ") " + autores.get(i).nome()
                        + (a.autorIds().contains(autores.get(i).id()) ? "  [marcado]" : ""));
            }
            if (!autores.isEmpty()) {
                String ra = ler("Autores (números) [" + (a.autorIds().isEmpty() ? "todos" : "marcados") + "]: ");
                if (ra.equals(".")) {
                    f.autores(Set.of());
                } else if (!ra.isEmpty()) {
                    f.autores(escolherVarios(autores, ra).stream().map(Autor::id).collect(Collectors.toSet()));
                }
            }
        }
        LocalDate de = lerData("Data oficial a partir de (dd/mm/aaaa)", a.dataDe());
        LocalDate ate = lerData("Data oficial até (dd/mm/aaaa)", a.dataAte());
        f.periodo(de, ate);
        String pal = ler("Palavras [" + (a.palavras() == null ? "nenhuma" : a.palavras()) + "]: ");
        if (pal.equals(".")) {
            f.palavras(null);
        } else if (!pal.isEmpty()) {
            f.palavras(pal);
        }
        String txt = ler("Palavras no texto do PDF [" + (a.textoIntegral() == null ? "nenhuma" : a.textoIntegral()) + "]: ");
        if (txt.equals(".")) {
            f.textoIntegral(null);
        } else if (!txt.isEmpty()) {
            prepararTextos();
            f.textoIntegral(txt);
        }
        String sit = ler("Situação: P protocoladas, C canceladas, T todas [" + switch (a.situacao()) {
            case VIGENTES -> "P"; case CANCELADAS -> "C"; case TODAS -> "T"; } + "]: ").toLowerCase();
        switch (sit) {
            case "p" -> f.situacao(SituacaoNaPesquisa.VIGENTES);
            case "c" -> f.situacao(SituacaoNaPesquisa.CANCELADAS);
            case "t" -> f.situacao(SituacaoNaPesquisa.TODAS);
            case "" -> { }
            default -> t.linha("  Resposta não reconhecida; mantido: " + a.situacao().descricao() + ".");
        }
        if (sessao.papel().gestor()) {
            List<Usuario> usuarios = s.identidade().listar(sessao);
            for (int i = 0; i < usuarios.size(); i++) {
                t.linha("   " + (i + 1) + ") " + usuarios.get(i).login() + " - " + usuarios.get(i).nome()
                        + (a.protocoladoPor().contains(usuarios.get(i).id()) ? "  [marcado]" : ""));
            }
            String rp = ler("Protocoladas por (números) [" + (a.protocoladoPor().isEmpty() ? "qualquer usuário" : "marcados")
                    + "]: ");
            if (rp.equals(".")) {
                f.protocoladoPor(Set.of());
            } else if (!rp.isEmpty()) {
                f.protocoladoPor(escolherVarios(usuarios, rp).stream().map(Usuario::id).collect(Collectors.toSet()));
            }
        }
        f.comCorrecao(lerSimNao("Só corrigidas (S), só nunca corrigidas (N)", a.comCorrecao()));
        f.comAssinatura(lerSimNao("Só com PDF assinado (S), só sem (N)", a.comAssinatura()));
        OrdemDaPesquisa[] ordens = OrdemDaPesquisa.values();
        for (int i = 0; i < ordens.length; i++) {
            t.linha("   " + (i + 1) + ") " + ordens[i].descricao());
        }
        String ro = ler("Ordem [" + a.ordem().descricao() + "]: ");
        if (!ro.isEmpty()) {
            f.ordem(item(List.of(ordens), ro));
        }
        return f.montar();
    }

    private static Integer nulo(int v) {
        return v == 0 ? null : v;
    }

    private int inteiro(String r) {
        try {
            return Integer.parseInt(r.strip());
        } catch (NumberFormatException e) {
            throw new ErroDeDominio("número inválido: " + r);
        }
    }

    /** {de, até} (0 = aberto); nulo limpa. Mantém o atual com Enter. */
    private int[] lerIntervalo(String rotulo, Integer de, Integer ate) {
        String atual = de == null && ate == null ? "todos" : Objects.equals(de, ate) ? String.valueOf(de)
                : (de == null ? "" : de) + "-" + (ate == null ? "" : ate);
        String r = ler(rotulo + " [" + atual + "]: ");
        if (r.isEmpty()) {
            return new int[] {de == null ? 0 : de, ate == null ? 0 : ate};
        }
        if (r.equals(".")) {
            return null;
        }
        String[] partes = r.split("-", -1);
        if (partes.length == 1) {
            int n = inteiro(partes[0]);
            return new int[] {n, n};
        }
        return new int[] {partes[0].isBlank() ? 0 : inteiro(partes[0]), partes[1].isBlank() ? 0 : inteiro(partes[1])};
    }

    private LocalDate lerData(String rotulo, LocalDate atual) {
        while (true) {
            String r = ler(rotulo + " [" + (atual == null ? "sem limite" : atual.format(DATA)) + "]: ");
            if (r.isEmpty()) {
                return atual;
            }
            if (r.equals(".")) {
                return null;
            }
            try {
                return LocalDate.parse(r, DATA);
            } catch (DateTimeParseException e) {
                t.linha("Formato esperado: dd/mm/aaaa (ex.: 05/03/2026).");
            }
        }
    }

    private Boolean lerSimNao(String rotulo, Boolean atual) {
        String r = ler(rotulo + " [" + (atual == null ? "indiferente" : atual ? "S" : "N") + "]: ").toLowerCase();
        return switch (r) {
            case "s" -> Boolean.TRUE;
            case "n" -> Boolean.FALSE;
            case "." -> null;
            case "" -> atual;
            default -> {
                t.linha("  Resposta não reconhecida; mantido o valor atual.");
                yield atual;
            }
        };
    }

    private void exportarRelatorio() {
        exigir(Permissao.EXPORTAR);
        List<TipoDeRelatorio> tipos = new ArrayList<>(List.of(TipoDeRelatorio.values()));
        if (!sessao.papel().gestor()) {
            tipos.remove(TipoDeRelatorio.AUDITORIA);
        }
        for (int i = 0; i < tipos.size(); i++) {
            t.linha("   " + (i + 1) + ") " + tipos.get(i).titulo()
                    + (tipos.get(i) == TipoDeRelatorio.AUDITORIA ? " (administrador e suporte)" : ""));
        }
        TipoDeRelatorio tipo = item(tipos, ler("Relatório: "));
        if (tipo == TipoDeRelatorio.AUDITORIA) {
            exportarAuditoria();
            return;
        }
        FiltroDeMaterias filtro;
        if (tipo == TipoDeRelatorio.RESULTADO_DA_PESQUISA) {
            if (ultimoFiltro == null) {
                t.linha("Faça uma pesquisa antes (R ou A).");
                return;
            }
            filtro = ultimoFiltro;
        } else if (tipo != TipoDeRelatorio.REUTILIZACOES && ultimoFiltro != null
                && t.perguntar("Usar os filtros da última pesquisa? (S/N): ").equalsIgnoreCase("s")) {
            filtro = ultimoFiltro;
        } else {
            String ex = ler("Exercício [" + s.materias().exercicioAtual() + "] (\"todos\" para todos): ");
            filtro = ex.equalsIgnoreCase("todos") ? FiltroDeMaterias.todas()
                    : FiltroDeMaterias.doExercicio(ex.isEmpty() ? s.materias().exercicioAtual() : inteiro(ex));
            if (tipo == TipoDeRelatorio.CORRECOES) {
                filtro = filtro.comSituacao(SituacaoNaPesquisa.TODAS);
            }
        }
        Periodo periodo = Periodo.todo();
        if (tipo == TipoDeRelatorio.CORRECOES || tipo == TipoDeRelatorio.REUTILIZACOES) {
            String qual = tipo == TipoDeRelatorio.CORRECOES ? "Correções" : "Números escolhidos";
            periodo = new Periodo(lerData(qual + " a partir de (dd/mm/aaaa)", null), lerData(qual + " até (dd/mm/aaaa)", null));
        }
        exportar(tipo, filtro, periodo);
    }

    private void exportarAuditoria() {
        LocalDate de = lerData("Registros a partir de (dd/mm/aaaa)", null);
        LocalDate ate = lerData("Registros até (dd/mm/aaaa)", null);
        List<Usuario> usuarios = s.identidade().listar(sessao);
        for (int i = 0; i < usuarios.size(); i++) {
            t.linha("   " + (i + 1) + ") " + usuarios.get(i).login() + " - " + usuarios.get(i).nome());
        }
        String ru = ler("Usuário (número) [todos]: ");
        String usuarioId = ru.isEmpty() ? null : item(usuarios, ru).id();
        AcaoAuditada[] acoes = AcaoAuditada.values();
        for (int i = 0; i < acoes.length; i++) {
            t.linha(String.format("   %2d) %s", i + 1, acoes[i].descricao()));
        }
        String ra = ler("Ações (números separados por vírgula) [todas]: ");
        Set<AcaoAuditada> escolhidas = ra.isEmpty() ? Set.of() : Set.copyOf(escolherVarios(List.of(acoes), ra));
        FiltroDoRelatorioDeAuditoria f = new FiltroDoRelatorioDeAuditoria(new Periodo(de, ate), usuarioId, escolhidas);
        Destino d = lerDestino();
        t.linha("Relatório gravado: " + s.relatorios().exportarAuditoria(sessao, f, d.formato(), d.pasta(), d.separador()));
    }

    private record Destino(FormatoDeRelatorio formato, char separador, Path pasta) {}

    private Destino lerDestino() {
        String rf = ler("Formato: P = PDF, C = CSV, X = XLSX (Excel) [P]: ").toLowerCase();
        FormatoDeRelatorio formato = switch (rf) {
            case "", "p" -> FormatoDeRelatorio.PDF;
            case "c" -> FormatoDeRelatorio.CSV;
            case "x" -> FormatoDeRelatorio.XLSX;
            default -> throw new ErroDeDominio("formato inválido: " + rf);
        };
        char sep = ';';
        if (formato == FormatoDeRelatorio.CSV) {
            String rs = ler("Separador: ; (padrão, Excel em português) ou , [;]: ");
            sep = rs.equals(",") ? ',' : ';';
        }
        Path padrao = pastaDeDados.resolve("relatorios");
        String rp = ler("Pasta de destino [" + padrao + "]: ");
        return new Destino(formato, sep, rp.isEmpty() ? padrao : caminhoDePasta(rp));
    }

    private void exportar(TipoDeRelatorio tipo, FiltroDeMaterias filtro) {
        exportar(tipo, filtro, Periodo.todo());
    }

    private void exportar(TipoDeRelatorio tipo, FiltroDeMaterias filtro, Periodo periodo) {
        exigir(Permissao.EXPORTAR);
        Destino d = lerDestino();
        Path arquivo = s.relatorios().exportar(sessao, tipo, filtro, periodo, d.formato(), d.pasta(), d.separador());
        t.linha("Relatório gravado: " + arquivo);
    }

    // ------------------------------------------------------------------ dados da Câmara

    // ------------------------------------------------------------------ diagnóstico (suporte)

    private void diagnostico() {
        t.linha();
        t.linha("--- DIAGNÓSTICO TÉCNICO --- (só lê e aponta; nada é corrigido automaticamente)");
        t.linha(" R  Rápido: banco (conferência rápida), PDFs (existência e tamanho), relógio, backup, contas...");
        t.linha(" C  Completo: também a estrutura inteira do banco e o SHA-256 de cada PDF (pode demorar)");
        String op = t.perguntar("Opção [R]: ").toLowerCase();
        if (op.equals("0") || op.equals("-")) {
            return;
        }
        boolean completo = op.equals("c");
        t.linha(completo ? "Conferindo tudo; com muitos PDFs, isto leva alguns minutos..." : "Conferindo...");
        ServicoDeDiagnostico.Diagnostico d = s.diagnostico().executar(sessao, completo,
                n -> { if (n % 500 == 0) { t.linha("  " + n + " PDFs conferidos..."); } });
        String area = null;
        for (ServicoDeDiagnostico.Item i : d.itens()) {
            if (!i.area().equals(area)) {
                area = i.area();
                t.linha();
                t.linha(area);
            }
            t.linha(String.format("  [%-10s] %s: %s", i.gravidade().descricao(), i.titulo(), i.detalhe()));
        }
        t.linha();
        t.linha("Resultado: " + d.resumo() + ".");
        if (t.perguntar("Gravar o relatório em arquivo de texto (sem nomes, logins nem ementas)? (S/N): ")
                .equalsIgnoreCase("s")) {
            t.linha("Relatório gravado em: " + s.diagnostico().gravar(sessao, d));
        }
    }

    // ------------------------------------------------------------------ acervo de leis (§9)

    private void menuAcervo() {
        while (true) {
            t.linha();
            t.linha("--- ACERVO DE LEIS --- (local, colocado à mão; " + s.acervo().quantidade(sessao) + " leis)");
            t.linha(" P  Pesquisar (palavras na ementa e no texto do PDF, tipo, ano, situação)");
            t.linha(" L  Listar todas (mais novas primeiro)");
            t.linha(" N  Cadastrar uma lei");
            t.linha(" I  Importar planilha (CSV ou XLSX)");
            t.linha(" M  Como montar a planilha");
            t.linha(" 0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty() || op.equals("-")) {
                return;
            }
            tentar(() -> {
                switch (op) {
                    case "p" -> listarLeis(lerFiltroDeLeis());
                    case "l" -> listarLeis(FiltroDeLeis.TODAS);
                    case "n" -> cadastrarLei();
                    case "i" -> importarPlanilhaDeLeis();
                    case "m" -> modeloDePlanilha();
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    private FiltroDeLeis lerFiltroDeLeis() {
        t.linha("(Enter deixa o filtro em branco; - desiste)");
        String palavras = ler("Palavras: ");
        boolean noTexto = palavras.isBlank() || !t.perguntar("Procurar também no texto do PDF das leis? (S/N) [S]: ")
                .equalsIgnoreCase("n");
        TipoNormativo tipo = lerTipoNormativo(null, true);
        Integer numero = lerInteiroOpcional("Número: ");
        Integer anoDe = lerInteiroOpcional("Ano, a partir de: ");
        Integer anoAte = lerInteiroOpcional("Ano, até: ");
        SituacaoDaLei situacao = lerSituacaoDaLei(null, true);
        return new FiltroDeLeis(palavras, noTexto, tipo, numero, anoDe, anoAte, situacao);
    }

    private void listarLeis(FiltroDeLeis filtro) {
        int pagina = 1;
        while (true) {
            ServicoDeAcervo.Pagina p = s.acervo().pesquisar(sessao, filtro, pagina);
            t.linha();
            t.linha(p.total() + (p.total() == 1 ? " lei encontrada" : " leis encontradas")
                    + (p.total() > 0 ? " - página " + p.pagina() + " de " + p.paginas() : ""));
            for (int i = 0; i < p.leis().size(); i++) {
                Lei l = p.leis().get(i);
                t.linha(String.format("  %2d) %s - %s%s", i + 1, l.identificacao(), l.dados().situacao().descricao(),
                        l.pdf().isPresent() ? " - com PDF" : ""));
                t.linha("      " + resumir(l.dados().ementa(), 110));
                p.trecho(l.id()).ifPresent(tr -> t.linha("      no texto: " + tr));
            }
            if (p.total() == 0) {
                return;
            }
            String op = t.perguntar("Número abre a lei; + próxima página; < anterior; Enter volta: ").strip();
            if (op.isEmpty() || op.equals("-") || op.equals("0")) {
                return;
            }
            if (op.equals("+")) {
                pagina = Math.min(p.paginas(), pagina + 1);
            } else if (op.equals("<")) {
                pagina = Math.max(1, pagina - 1);
            } else {
                Lei escolhida = item(p.leis(), op);
                tentar(() -> verLei(escolhida.id()));
            }
        }
    }

    private void verLei(String id) {
        while (true) {
            Optional<Lei> achada = s.acervo().buscar(sessao, id);
            if (achada.isEmpty()) {
                t.linha("A lei não está mais no acervo.");
                return;
            }
            Lei l = achada.get();
            t.linha();
            t.linha("=== " + l.identificacao() + " === (LEI do acervo, não é matéria protocolada)");
            ServicoDeAcervo.descrever(l).forEach((k, v) -> {
                if (!k.equals("lei")) {
                    t.linha("  " + k + ": " + v);
                }
            });
            s.acervo().textoDoPdf(sessao, id).ifPresent(tx -> t.linha("  texto do PDF para a pesquisa: "
                    + tx.descricao()));
            s.acervo().caminhoDoPdf(sessao, id).ifPresent(c -> t.linha("  arquivo guardado: " + c));
            t.linha("  cadastrada em " + DATA_HORA.format(l.cadastradaEm().atZone(s.calendario().fuso()))
                    + ", alterada em " + DATA_HORA.format(l.alteradaEm().atZone(s.calendario().fuso())));
            t.linha(" A  Alterar os dados   F  Anexar ou trocar o PDF   R  Retirar o PDF   X  Excluir   0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty() || op.equals("-")) {
                return;
            }
            boolean[] excluida = {false};
            tentar(() -> {
                switch (op) {
                    case "a" -> {
                        DadosDaLei novos = lerDadosDaLei(l.dados());
                        s.acervo().alterar(sessao, id, novos);
                        t.linha("Lei alterada.");
                    }
                    case "f" -> {
                        Path pdf = lerCaminho("Caminho do PDF da lei: ");
                        s.acervo().anexarPdf(sessao, id, pdf);
                        t.linha("PDF anexado. O texto foi lido para a pesquisa"
                                + " (PDF digitalizado: faça o OCR em 13 > T).");
                    }
                    case "r" -> {
                        t.linha("Retirar o PDF da lei? O arquivo continua na guarda interna.");
                        if (confirmar()) {
                            s.acervo().removerPdf(sessao, id);
                            t.linha("PDF retirado.");
                        }
                    }
                    case "x" -> {
                        t.linha("Excluir a " + l.identificacao() + " do acervo? Os dados ficam na auditoria.");
                        if (confirmar()) {
                            s.acervo().excluir(sessao, id);
                            t.linha("Lei excluída.");
                            excluida[0] = true;
                        }
                    }
                    default -> t.linha("Opção inválida.");
                }
            });
            if (excluida[0]) {
                return;
            }
        }
    }

    private void cadastrarLei() {
        t.linha("(digite - em qualquer pergunta para desistir)");
        DadosDaLei dados = lerDadosDaLei(null);
        String resp = ler("Caminho do PDF da lei (opcional; Enter = sem PDF): ");
        Path pdf = resp.isBlank() ? null : caminho(resp);
        Lei l = s.acervo().cadastrar(sessao, dados, pdf);
        t.linha("Cadastrada: " + l.identificacao() + (pdf == null ? "" : ", com PDF"));
    }

    /** @param atual {@code null} para uma lei nova; senão, Enter mantém cada valor */
    private DadosDaLei lerDadosDaLei(DadosDaLei atual) {
        if (atual != null) {
            t.linha("(Enter mantém o valor atual)");
        }
        String padrao = atual != null ? atual.jurisdicao() : s.acervo().jurisdicaoPadrao(sessao).orElse("");
        String jurisdicao = lerOuManter("Jurisdição [" + padrao + "]: ", padrao);
        TipoNormativo tipo = lerTipoNormativo(atual == null ? null : atual.tipo(), false);
        int numero = atual == null ? lerInteiroObrigatorio("Número: ")
                : lerInteiro("Número [" + atual.numero() + "]: ", atual.numero());
        int ano = atual == null ? lerInteiroObrigatorio("Ano: ") : lerInteiro("Ano [" + atual.ano() + "]: ", atual.ano());
        String ementa = atual == null ? ler("Ementa: ") : lerOuManter("Ementa [" + resumir(atual.ementa(), 60) + "]: ",
                atual.ementa());
        LocalDate publicacao = lerDataDaLei("Data de publicação (dd/mm/aaaa; . = sem data)",
                atual == null ? null : atual.publicacao());
        SituacaoDaLei situacao = lerSituacaoDaLei(atual == null ? SituacaoDaLei.DESCONHECIDA : atual.situacao(), false);
        String nota = lerTextoOpcional("Observação da situação (ex.: revogada pela Lei nº 50/2020)",
                atual == null ? null : atual.notaDaSituacao());
        String link = lerTextoOpcional("Link no portal oficial (https://...)", atual == null ? null : atual.link());
        return new DadosDaLei(jurisdicao, tipo, numero, ano, ementa, publicacao, situacao, nota, link);
    }

    private int lerInteiroObrigatorio(String pergunta) {
        while (true) {
            Integer n = lerInteiroOpcional(pergunta);
            if (n != null) {
                return n;
            }
            t.linha("Informe um número.");
        }
    }

    /** Enter mantém; "." apaga. */
    private String lerTextoOpcional(String rotulo, String atual) {
        String r = ler(rotulo + " [" + (atual == null ? "" : atual) + "]" + (atual == null ? "" : " (. apaga)") + ": ");
        if (r.isEmpty()) {
            return atual;
        }
        return r.equals(".") ? null : r;
    }

    private LocalDate lerDataDaLei(String rotulo, LocalDate atual) {
        while (true) {
            String r = ler(rotulo + " [" + (atual == null ? "" : atual.format(DATA)) + "]: ");
            if (r.isEmpty()) {
                return atual;
            }
            if (r.equals(".")) {
                return null;
            }
            try {
                return PlanilhaDeLeis.data(r);
            } catch (ErroDeDominio e) {
                t.linha("Formato esperado: dd/mm/aaaa (ex.: 05/03/2020).");
            }
        }
    }

    /** @param vazioPermitido Enter = nenhum (filtro) */
    private TipoNormativo lerTipoNormativo(TipoNormativo atual, boolean vazioPermitido) {
        TipoNormativo[] tipos = TipoNormativo.values();
        StringBuilder b = new StringBuilder("Tipo:");
        for (int i = 0; i < tipos.length; i++) {
            b.append(' ').append(i + 1).append('=').append(tipos[i].nome());
        }
        t.linha(b.toString());
        while (true) {
            String r = ler("Tipo [" + (atual != null ? atual.nome() : vazioPermitido ? "todos" : "") + "]: ").strip();
            if (r.isEmpty()) {
                if (atual != null || vazioPermitido) {
                    return atual;
                }
                continue;
            }
            Optional<TipoNormativo> tp = itemOpcional(List.of(tipos), r).or(() -> TipoNormativo.reconhecer(r));
            if (tp.isPresent()) {
                return tp.get();
            }
            t.linha("Escolha um número de 1 a " + tipos.length + ".");
        }
    }

    private SituacaoDaLei lerSituacaoDaLei(SituacaoDaLei atual, boolean vazioPermitido) {
        SituacaoDaLei[] sit = SituacaoDaLei.values();
        StringBuilder b = new StringBuilder("Situação:");
        for (int i = 0; i < sit.length; i++) {
            b.append(' ').append(i + 1).append('=').append(sit[i].descricao());
        }
        t.linha(b.toString());
        while (true) {
            String r = ler("Situação [" + (atual != null ? atual.descricao() : vazioPermitido ? "todas" : "") + "]: ")
                    .strip();
            if (r.isEmpty()) {
                return atual;
            }
            Optional<SituacaoDaLei> sl = itemOpcional(List.of(sit), r);
            if (sl.isPresent()) {
                return sl.get();
            }
            t.linha("Escolha um número de 1 a " + sit.length + ".");
        }
    }

    private void modeloDePlanilha() {
        t.linha();
        t.linha("A primeira linha da planilha tem os nomes das colunas, em qualquer ordem:");
        t.linha("  obrigatórias: tipo | número | ano | ementa");
        t.linha("  opcionais:    publicação | situação | observação | link | jurisdição");
        t.linha("Tipo: Lei (ou Lei Ordinária), Lei Complementar, Lei Orgânica, Emenda à Lei Orgânica,");
        t.linha("      Decreto Legislativo, Resolução, Decreto (ou as siglas LO, LC, LOM, ELOM, DL, RES, DEC).");
        t.linha("Número: 12, 1.234 ou 12/2020 (aí a coluna ano pode faltar). Publicação: dd/mm/aaaa.");
        t.linha("Situação: vigente, revogada, revogada em parte, ou vazio (= situação não informada).");
        t.linha("Jurisdição vazia: vale o município dos Dados da Câmara ("
                + s.acervo().jurisdicaoPadrao(sessao).orElse("ainda não informado") + ").");
        t.linha("CSV: separado por ponto e vírgula, vírgula ou tabulação, em UTF-8 ou no padrão do Excel.");
        t.linha("Exemplo (CSV):");
        t.linha("  tipo;número;ano;ementa;publicação;situação");
        t.linha("  Lei;12;2020;Dispõe sobre a coleta seletiva de lixo.;10/03/2020;vigente");
        t.linha("Antes de gravar, o sistema mostra o que cada linha vai virar; leis já cadastradas não são alteradas.");
    }

    private void importarPlanilhaDeLeis() {
        Path arquivo = lerCaminho("Caminho da planilha (.xlsx ou .csv): ");
        ServicoDeAcervo.Previa p = s.acervo().prever(sessao, arquivo);
        t.linha();
        t.linha("Prévia de " + p.arquivo() + " (nada foi gravado ainda):");
        for (ServicoDeAcervo.Destino d : ServicoDeAcervo.Destino.values()) {
            long n = p.quantas(d);
            if (n > 0) {
                t.linha(String.format("  %5d  %s", n, d.descricao()));
            }
        }
        if (!p.colunasIgnoradas().isEmpty()) {
            t.linha("  Colunas não reconhecidas (ignoradas): " + String.join(", ", p.colunasIgnoradas()));
        }
        int mostradas = 0;
        for (ServicoDeAcervo.LinhaDaPrevia l : p.linhas()) {
            if (l.destino() == ServicoDeAcervo.Destino.ERRO || l.destino() == ServicoDeAcervo.Destino.DIVERGENTE) {
                if (mostradas++ == 20) {
                    t.linha("  ... (mais linhas com erro ou divergência)");
                    break;
                }
                t.linha("  linha " + l.linha() + ": " + (l.destino() == ServicoDeAcervo.Destino.ERRO ? l.detalhe()
                        : l.detalhe() + " já está no acervo com outros dados:"));
                l.diferencas().forEach((campo, v) -> t.linha("      " + campo + ": no acervo \"" + v[0]
                        + "\"; na planilha \"" + v[1] + "\""));
            }
        }
        long novas = p.quantas(ServicoDeAcervo.Destino.NOVA);
        if (novas == 0) {
            t.linha("Nenhuma lei nova para cadastrar.");
            return;
        }
        if (!t.perguntar("Cadastrar as " + novas + (novas == 1 ? " lei nova" : " leis novas") + "? (S/N): ")
                .equalsIgnoreCase("s")) {
            t.linha("Nada foi gravado.");
            return;
        }
        int gravadas = s.acervo().importar(sessao, p);
        t.linha(gravadas + (gravadas == 1 ? " lei cadastrada." : " leis cadastradas.")
                + " A importação fica na auditoria.");
    }

    private void menuDadosDaCamara() {
        while (true) {
            t.linha();
            t.linha("--- DADOS DA CÂMARA ---");
            t.linha("Valem para os próximos protocolos. Matérias já protocoladas, mesmo corrigidas, mantêm os dados da época.");
            Optional<RegistroInstitucional> atual = s.instituicao().vigente(sessao);
            if (atual.isEmpty()) {
                t.linha("(ainda não preenchidos: o selo e o comprovante saem sem o nome da instituição)");
            } else {
                mostrarDadosDaCamara(atual.get());
            }
            t.linha("Fuso horário: " + s.instituicao().fusoEmUso().getId() + " ("
                    + CalendarioInstitucional.FUSOS_DO_BRASIL.getOrDefault(s.instituicao().fusoEmUso().getId(), "")
                    + ")" + (s.instituicao().fusoConfigurado(sessao).equals(s.instituicao().fusoEmUso()) ? ""
                            : "; passa a " + s.instituicao().fusoConfigurado(sessao).getId() + " na próxima abertura"));
            if (sessao.papel().gestor()) {
                t.linha(" A  Alterar os dados e os campos do selo");
                t.linha(" H  Histórico de alterações");
            }
            if (sessao.papel() == Papel.SUPORTE) {
                t.linha(" R  Registrar acerto do relógio do computador (se esteve adiantado; só suporte)");
                t.linha(" F  Fuso horário da Câmara (só suporte)");
            }
            t.linha(" 0  Voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            switch (op) {
                case "0", "" -> {
                    return;
                }
                case "a" -> tentar(() -> {
                    DadosInstitucionais novos = lerDadosDaCamara(atual.map(RegistroInstitucional::dados).orElse(null));
                    t.linha("Ficará assim:");
                    novos.descrever().forEach((k, v) -> t.linha("  " + k + ": " + v));
                    if (!novos.linhasDoSelo().isEmpty()) {
                        t.linha("  linhas a mais no selo Institucional: " + String.join(" | ", novos.linhasDoSelo()));
                    }
                    if (!confirmar()) {
                        throw new Desistencia();
                    }
                    s.instituicao().alterar(sessao, novos);
                    t.linha("Dados da Câmara gravados. Valem a partir do próximo protocolo e das prévias.");
                });
                case "r" -> tentar(() -> {
                    t.linha("Use só se o relógio do computador esteve adiantado e já foi acertado: registros");
                    t.linha("gravados com a data adiantada deixam de bloquear o protocolo. Hora do computador agora: "
                            + dataHora(Instant.now()) + ".");
                    String motivo = ler("Motivo (obrigatório; - desiste): ");
                    String senha = t.perguntarSenha("Confirme com a sua senha: ");
                    s.materias().reconhecerAcertoDoRelogio(sessao, senha, motivo);
                    t.linha("Acerto do relógio registrado na auditoria.");
                });
                case "f" -> tentar(() -> {
                    List<String> ids = List.copyOf(CalendarioInstitucional.FUSOS_DO_BRASIL.keySet());
                    for (int i = 0; i < ids.size(); i++) {
                        t.linha(String.format(" %2d  %-22s %s", i + 1, ids.get(i),
                                CalendarioInstitucional.FUSOS_DO_BRASIL.get(ids.get(i))));
                    }
                    int n = lerInteiro("Número do fuso: ", 0);
                    if (n < 1 || n > ids.size()) {
                        throw new Desistencia();
                    }
                    s.instituicao().configurarFuso(sessao, ids.get(n - 1));
                    t.linha("Fuso gravado. Vale a partir da próxima abertura do aplicativo.");
                });
                case "h" -> tentar(() -> {
                    List<RegistroInstitucional> h = s.instituicao().historico(sessao);
                    if (h.isEmpty()) {
                        t.linha("Nenhuma alteração registrada.");
                    }
                    for (RegistroInstitucional reg : h) {
                        t.linha("- desde " + dataHora(reg.vigenteDesde()) + " (registro " + reg.id() + ")");
                        reg.dados().descrever().forEach((k, v) -> t.linha("    " + k + ": " + v));
                    }
                });
                default -> t.linha("Opção inválida.");
            }
        }
    }

    private void mostrarDadosDaCamara(RegistroInstitucional reg) {
        reg.dados().descrever().forEach((k, v) -> t.linha("  " + k + ": " + v));
        t.linha("  (em vigor desde " + dataHora(reg.vigenteDesde()) + ")");
    }

    /** Pergunta campo a campo. Enter mantém o valor atual; "." apaga um campo opcional. */
    private DadosInstitucionais lerDadosDaCamara(DadosInstitucionais a) {
        t.linha("(Enter mantém o valor atual; \".\" apaga um campo opcional; - desiste)");
        String nome = lerCampo("Nome da instituição", a == null ? null : a.nome(), true);
        String depto = lerCampo("Departamento (opcional)", a == null ? null : a.departamento(), false);
        String municipio = lerCampo("Município (opcional)", a == null ? null : a.municipio(), false);
        String uf = null;
        while (municipio != null) {
            uf = lerCampo("UF", a == null ? null : a.uf(), true).toUpperCase(java.util.Locale.ROOT);
            if (DadosInstitucionais.UFS.contains(uf)) {
                break;
            }
            t.linha("  UF inválida; use a sigla, ex.: PI.");
        }
        String cnpj;
        while (true) {
            cnpj = lerCampo("CNPJ (opcional)", a == null ? null : a.cnpj(), false);
            try {
                cnpj = cnpj == null ? null : Cnpj.validar(cnpj);
                break;
            } catch (ErroDeDominio e) {
                t.linha("  " + e.getMessage() + "; digite de novo (\".\" deixa sem CNPJ).");
            }
        }
        String cnpjFinal = cnpj;
        String livre = lerCampo("Texto livre do selo (opcional, até " + DadosInstitucionais.MAX_TEXTO_LIVRE
                + " caracteres)", a == null ? null : a.textoLivre(), false);
        Set<CampoDoSelo> atuais = a == null ? EnumSet.of(CampoDoSelo.INSTITUICAO) : a.noSelo();
        t.linha("Campos opcionais no selo (só no modelo Institucional; os essenciais sempre aparecem):");
        CampoDoSelo[] campos = CampoDoSelo.values();
        for (int i = 0; i < campos.length; i++) {
            t.linha("   " + (i + 1) + ") " + campos[i].descricao() + (atuais.contains(campos[i]) ? "  [no selo]" : ""));
        }
        while (true) {
            String r = ler("Números separados por vírgula (0 = nenhum; Enter mantém os marcados): ");
            Set<CampoDoSelo> escolha = EnumSet.noneOf(CampoDoSelo.class);
            if (r.isEmpty()) {
                escolha.addAll(atuais);
            } else if (!r.equals("0")) {
                try {
                    for (String p : r.split("[,; ]+")) {
                        escolha.add(campos[Integer.parseInt(p) - 1]);
                    }
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                    t.linha("  Resposta inválida; digite os números da lista.");
                    continue;
                }
            }
            // campo apagado sai do selo sozinho, em vez de dar erro
            if (r.isEmpty()) {
                escolha.removeIf(c -> switch (c) {
                    case INSTITUICAO -> false;
                    case DEPARTAMENTO -> depto == null;
                    case MUNICIPIO -> municipio == null;
                    case CNPJ -> cnpjFinal == null;
                    case TEXTO_LIVRE -> livre == null;
                });
            }
            return new DadosInstitucionais(nome, depto, municipio, uf, cnpjFinal, livre, escolha, lerLogo(a == null ? null : a.logo()));
        }
    }

    /** Logo do selo: Enter mantém; N lê um SVG; A ajusta cor, lado e tamanho; R retira. */
    private LogoDoSelo lerLogo(LogoDoSelo atual) {
        t.linha("Logo no selo (só nos modelos Institucional e Minimalista; SVG vetorial, recolorido numa cor só):");
        t.linha("  atual: " + (atual == null ? "nenhuma" : atual.descricao()));
        while (true) {
            String r = ler("  Enter mantém; N nova logo (arquivo SVG)" + (atual == null ? "" : "; A ajustar cor, lado e tamanho; R retirar")
                    + ": ").toLowerCase(java.util.Locale.ROOT);
            try {
                switch (r) {
                    case "" -> {
                        return atual;
                    }
                    case "r" -> {
                        if (atual != null) {
                            return null;
                        }
                    }
                    case "a" -> {
                        if (atual != null) {
                            return ajustarLogo(atual.svg(), atual);
                        }
                    }
                    case "n" -> {
                        Path p = lerCaminho("  Caminho do arquivo .svg: ");
                        if (Files.size(p) > LogoDoSelo.MAX_BYTES) {
                            throw new ErroDeDominio("o SVG da logo passa de " + LogoDoSelo.MAX_BYTES / 1024 + " KB; simplifique-o no editor");
                        }
                        String svg = new String(Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8);
                        if (svg.startsWith("\uFEFF")) {
                            svg = svg.substring(1);
                        }
                        LeitorDeSvg.ler(svg); // confere antes de perguntar o resto
                        return ajustarLogo(svg, atual);
                    }
                    default -> {
                    }
                }
                t.linha("  Resposta inválida.");
            } catch (ErroDeDominio e) {
                t.linha("  Logo recusada: " + e.getMessage());
            } catch (java.io.IOException e) {
                t.linha("  Não consegui ler o arquivo: " + e.getMessage());
            }
        }
    }

    private LogoDoSelo ajustarLogo(String svg, LogoDoSelo atual) {
        LogoDoSelo.Cor cor = atual == null ? LogoDoSelo.Cor.CINZA_CLARO : atual.cor();
        String c = ler("  Cor: 1) cinza claro  2) cor do selo [" + cor.descricao() + "]: ");
        if (c.equals("1")) {
            cor = LogoDoSelo.Cor.CINZA_CLARO;
        } else if (c.equals("2")) {
            cor = LogoDoSelo.Cor.COR_DO_SELO;
        }
        LogoDoSelo.Lado lado = atual == null ? LogoDoSelo.Lado.ESQUERDA : atual.lado();
        String l = ler("  Lado: 1) à esquerda do texto  2) à direita [" + lado.descricao() + "]: ");
        if (l.equals("1")) {
            lado = LogoDoSelo.Lado.ESQUERDA;
        } else if (l.equals("2")) {
            lado = LogoDoSelo.Lado.DIREITA;
        }
        int tamanho = atual == null ? LogoDoSelo.MAX_TAMANHO : atual.tamanho();
        String tm = ler("  Altura em % da altura do selo (" + LogoDoSelo.MIN_TAMANHO + " a " + LogoDoSelo.MAX_TAMANHO + ") [" + tamanho + "]: ");
        if (!tm.isEmpty()) {
            try {
                tamanho = Integer.parseInt(tm.replace("%", "").strip());
            } catch (NumberFormatException e) {
                throw new ErroDeDominio("tamanho inválido: " + tm);
            }
        }
        return new LogoDoSelo(svg, cor, lado, tamanho);
    }

    private String lerCampo(String rotulo, String atual, boolean obrigatorio) {
        while (true) {
            String r = ler("  " + rotulo + (atual == null ? "" : " [" + atual + "]") + ": ");
            if (r.isEmpty()) {
                if (atual != null || !obrigatorio) {
                    return atual;
                }
                t.linha("  Campo obrigatório.");
                continue;
            }
            if (r.equals(".")) {
                if (obrigatorio) {
                    t.linha("  Este campo não pode ficar vazio.");
                    continue;
                }
                return null;
            }
            return r;
        }
    }

    // ------------------------------------------------------------------ numeração

    private void numeracao() {
        int exercicio = escolherExercicio();
        t.linha();
        t.linha("--- NUMERAÇÃO DE " + exercicio + " ---");
        mostrarSequencia("Protocolo geral", s.numeracao().consultar(sessao, Escopo.geral(exercicio)), null);
        for (TipoDeMateria tipo : s.tipos().listar(sessao, true)) {
            Sequencia seq = s.numeracao().consultar(sessao, Escopo.materia(exercicio, tipo.id()));
            if (seq.maiorAtribuido() > 0 || !seq.atribuicoes().isEmpty()) {
                mostrarSequencia(tipo.nome(), seq, tipo.sigla().orElse(null));
            }
        }
        String r = t.perguntar("Ver o histórico de um número? Digite G (geral) ou a sigla/nome do tipo [Enter = não]: ");
        if (r.isEmpty()) {
            return;
        }
        Sequencia seq;
        String sigla = null;
        if (r.equalsIgnoreCase("g")) {
            seq = s.numeracao().consultar(sessao, Escopo.geral(exercicio));
        } else {
            TipoDeMateria tipo = s.tipos().listar(sessao, true).stream()
                    .filter(x -> x.nome().equalsIgnoreCase(r) || x.sigla().map(r::equalsIgnoreCase).orElse(false))
                    .findFirst().orElseThrow(() -> new ErroDeDominio("tipo não encontrado: " + r));
            seq = s.numeracao().consultar(sessao, Escopo.materia(exercicio, tipo.id()));
            sigla = tipo.sigla().orElse(null);
        }
        Integer numero = lerInteiroOpcional("Número: ");
        if (numero == null) {
            return;
        }
        List<Atribuicao> hist = seq.historico(numero);
        if (hist.isEmpty()) {
            t.linha("  Nenhum registro para " + FormatoNumero.formatar(numero, exercicio, sigla) + ".");
        }
        for (Atribuicao a : hist) {
            t.linha("  " + a.estado() + " | " + a.origem() + " | reservado " + dataHoraSeg(a.reservadaEm())
                    + a.confirmadaEm().map(x -> " | confirmado " + dataHoraSeg(x)).orElse("")
                    + a.encerradaEm().map(x -> " | encerrado " + dataHoraSeg(x)).orElse("")
                    + a.motivo().map(x -> " | motivo: " + x).orElse("")
                    + a.motivoEncerramento().map(x -> " | motivo do encerramento: " + x).orElse(""));
        }
    }

    private void mostrarSequencia(String rotulo, Sequencia seq, String sigla) {
        List<Integer> livres = seq.numerosLivresParaReuso();
        t.linha(String.format("  %-28s maior atribuído: %s | próximo: %s | livres para reuso: %s", rotulo,
                seq.maiorAtribuido() == 0 ? "-"
                        : FormatoNumero.formatar(seq.maiorAtribuido(), seq.escopo().exercicio(), sigla),
                FormatoNumero.formatar(seq.proximoAutomatico(), seq.escopo().exercicio(), sigla),
                livres.isEmpty() ? "nenhum" : livres.stream().map(String::valueOf).collect(Collectors.joining(", "))));
    }

    // ------------------------------------------------------------------ usuários

    private void menuUsuarios() {
        while (true) {
            t.linha();
            t.linha("--- USUÁRIOS ---");
            List<Usuario> usuarios = s.identidade().listar(sessao);
            for (int i = 0; i < usuarios.size(); i++) {
                t.linha(String.format("  %2d) %s", i + 1, descreverUsuario(usuarios.get(i))));
            }
            t.linha(" c  criar   a  alterar nome/papel/permissões   d  ativar/desativar");
            t.linha(" r  redefinir senha   b  desbloquear   h  histórico (auditoria) do usuário");
            t.linha(" k  gerar código de recuperação de acesso   0  voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty()) {
                return;
            }
            tentar(() -> {
                switch (op) {
                    case "k" -> gerarCodigoDeRecuperacao();
                    case "c" -> {
                        t.linha("(digite - em qualquer pergunta para desistir)");
                        String login = ler("Login: ");
                        String nome = ler("Nome completo: ");
                        Papel papel = lerPapel(null);
                        Set<Permissao> permissoes = papel == Papel.OPERADOR ? lerPermissoes(Set.of()) : Set.of();
                        t.linha("Defina uma senha temporária; o usuário vai trocá-la no primeiro acesso.");
                        String senha = lerSenhaNova("Senha temporária: ");
                        Usuario u = s.identidade().criar(sessao, login, nome, papel, permissoes, senha);
                        t.linha("Criado: " + descreverUsuario(u));
                    }
                    case "a" -> {
                        Usuario u = escolher(usuarios, "Número do usuário: ");
                        t.linha("(Enter mantém o valor atual)");
                        String nome = lerOuManter("Nome [" + u.nome() + "]: ", u.nome());
                        Papel papel = lerPapel(u.papel());
                        Set<Permissao> permissoes = papel == Papel.OPERADOR ? lerPermissoes(u.permissoes()) : Set.of();
                        t.linha("Alterado: " + descreverUsuario(s.identidade().alterar(sessao, u.id(), nome, papel,
                                permissoes)));
                    }
                    case "d" -> {
                        Usuario u = escolher(usuarios, "Número do usuário: ");
                        Usuario r = s.identidade().ativar(sessao, u.id(), !u.ativo());
                        t.linha((r.ativo() ? "Ativado: " : "Desativado: ") + r.login());
                    }
                    case "r" -> {
                        Usuario u = escolher(usuarios, "Número do usuário: ");
                        String nova = lerSenhaNova("Senha temporária para " + u.login() + ": ");
                        String minha = t.perguntarSenha("Confirme com a SUA senha: ");
                        s.identidade().redefinirSenha(sessao, minha, u.id(), nova);
                        t.linha("Senha redefinida. " + u.login() + " vai trocá-la no próximo acesso.");
                    }
                    case "b" -> {
                        Usuario u = escolher(usuarios, "Número do usuário: ");
                        s.identidade().desbloquear(sessao, u.id());
                        t.linha("Desbloqueado: " + u.login());
                    }
                    case "h" -> {
                        Usuario u = escolher(usuarios, "Número do usuário: ");
                        t.linha("Ações feitas por " + u.login() + ":");
                        auditoria(FiltroDeAuditoria.doUsuario(u.id()));
                    }
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    private Papel lerPapel(Papel atual) {
        String sufixo = atual == null ? "" : " [" + atual.descricao() + "]";
        while (true) {
            String r = ler("Papel: O = operador, A = administrador, S = suporte" + sufixo + ": ").toLowerCase();
            if (r.isEmpty() && atual != null) {
                return atual;
            }
            switch (r) {
                case "o" -> { return Papel.OPERADOR; }
                case "a" -> { return Papel.ADMINISTRADOR; }
                case "s" -> { return Papel.SUPORTE; }
                default -> t.linha("Responda O, A ou S.");
            }
        }
    }

    private Set<Permissao> lerPermissoes(Set<Permissao> atuais) {
        Permissao[] todas = Permissao.values();
        t.linha("Permissões do operador:");
        for (int i = 0; i < todas.length; i++) {
            t.linha(String.format("  %d) [%s] %s", i + 1, atuais.contains(todas[i]) ? "x" : " ", todas[i].descricao()));
        }
        String r = ler("Números das permissões (vírgula; T = todas; Enter mantém as marcadas): ");
        if (r.isEmpty()) {
            return atuais;
        }
        if (r.equalsIgnoreCase("t")) {
            return EnumSet.allOf(Permissao.class);
        }
        EnumSet<Permissao> escolhidas = EnumSet.noneOf(Permissao.class);
        escolhidas.addAll(escolherVarios(List.of(todas), r));
        return escolhidas;
    }

    private String descreverUsuario(Usuario u) {
        return u.login() + " - " + u.nome() + " (" + u.papel().descricao() + ")"
                + (u.papel() == Papel.OPERADOR ? " permissões: " + (u.permissoes().isEmpty() ? "nenhuma"
                        : u.permissoes().stream().map(Permissao::descricao).collect(Collectors.joining(", "))) : "")
                + (u.trocarSenha() ? "  [senha temporária]" : "")
                + (u.bloqueado(java.time.Instant.now()) ? "  [BLOQUEADO até " + dataHora(u.bloqueadoAte().orElseThrow()) + "]"
                        : u.tentativasErradas() > 0 ? "  [" + u.tentativasErradas() + " senha(s) errada(s)]" : "")
                + (u.ativo() ? "" : "  (INATIVO)");
    }

    // ------------------------------------------------------------------ auditoria

    private void auditoria(FiltroDeAuditoria filtro) {
        List<EventoDeAuditoria> eventos = s.auditoria().listar(sessao, filtro);
        if (eventos.isEmpty()) {
            t.linha("  (nenhum registro)");
        }
        for (EventoDeAuditoria e : eventos.reversed()) {
            t.linha("  " + dataHoraSeg(e.ocorridoEm()) + " | " + e.usuario().orElse("(sistema)") + " | "
                    + e.acao().descricao());
            if (!e.antes().isEmpty()) {
                t.linha("      antes:  " + detalhes(e.antes()));
            }
            if (!e.depois().isEmpty()) {
                t.linha("      depois: " + detalhes(e.depois()));
            }
            e.motivoInformado().ifPresent(m -> t.linha("      motivo: " + m));
        }
    }

    private static String detalhes(Map<String, String> m) {
        return m.entrySet().stream().map(e -> e.getKey() + " = " + (e.getValue() == null ? "-" : e.getValue()))
                .collect(Collectors.joining(" | "));
    }

    // ------------------------------------------------------------------ leitura

    /** Lê uma resposta; "-" desiste da operação. */
    private String ler(String pergunta) {
        String r = t.perguntar(pergunta);
        if (r.equals("-")) {
            throw new Desistencia();
        }
        return r;
    }

    private String lerOuManter(String pergunta, String atual) {
        String r = ler(pergunta);
        return r.isEmpty() ? atual : r;
    }

    private Integer lerInteiroOpcional(String pergunta) {
        while (true) {
            String r = ler(pergunta);
            if (r.isEmpty()) {
                return null;
            }
            try {
                return Integer.parseInt(r);
            } catch (NumberFormatException e) {
                t.linha("Digite apenas números.");
            }
        }
    }

    private Instant lerDataOpcional(String pergunta) {
        while (true) {
            String r = ler(pergunta);
            if (r.isEmpty()) {
                return null;
            }
            try {
                LocalDateTime local = LocalDateTime.parse(r, DATA_HORA);
                return local.atZone(s.calendario().fuso()).toInstant();
            } catch (DateTimeParseException e) {
                t.linha("Formato esperado: dd/mm/aaaa hh:mm (ex.: 05/03/2026 14:30).");
            }
        }
    }

    private int escolherExercicio() {
        int atual = s.materias().exercicioAtual();
        Integer r = lerInteiroOpcional("Exercício [" + atual + "]: ");
        return r == null ? atual : r;
    }

    private boolean confirmar() {
        return t.perguntar("Confirma? (S/N): ").equalsIgnoreCase("s");
    }

    private <T> T escolher(List<T> itens, String pergunta) {
        if (itens.isEmpty()) {
            t.linha("Não há itens para escolher.");
            throw new Desistencia();
        }
        while (true) {
            String r = ler(pergunta);
            if (r.isEmpty()) {
                throw new Desistencia();
            }
            Optional<T> item = itemOpcional(itens, r);
            if (item.isPresent()) {
                return item.get();
            }
            t.linha("Escolha um número de 1 a " + itens.size() + ".");
        }
    }

    private static <T> T item(List<T> itens, String resposta) {
        return itemOpcional(itens, resposta)
                .orElseThrow(() -> new ErroDeDominio("número fora da lista: " + resposta));
    }

    private static <T> Optional<T> itemOpcional(List<T> itens, String resposta) {
        try {
            int i = Integer.parseInt(resposta.strip());
            return i >= 1 && i <= itens.size() ? Optional.of(itens.get(i - 1)) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static <T> List<T> escolherVarios(List<T> itens, String resposta) {
        List<T> escolhidos = new ArrayList<>();
        for (String parte : resposta.split("[,;\\s]+")) {
            if (!parte.isBlank()) {
                escolhidos.add(item(itens, parte));
            }
        }
        return escolhidos;
    }

    // ------------------------------------------------------------------ formatação

    private String dataHora(Instant instante) {
        return s.calendario().local(instante).format(DATA_HORA);
    }

    private String dataHoraSeg(Instant instante) {
        return s.calendario().local(instante).format(DATA_HORA_SEGUNDOS);
    }

    private static String resumir(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
