package gestormaterias.aplicacao.backup;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca.BackupEncontrado;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca.Listagem;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca.RetratoDoBanco;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import gestormaterias.dominio.backup.ManifestoDeBackup.DocumentoNoBackup;
import gestormaterias.dominio.backup.PoliticaDeBackup;
import gestormaterias.dominio.backup.RegistroDeBackup;
import gestormaterias.dominio.backup.TipoDeBackup;
import gestormaterias.dominio.backup.VerificacaoDeBackup;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Usuario;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Backup e restauração (§10).
 *
 * <p>APROVADO: completo semanal e incremental diário, destino configurável, retenção de 30 dias e
 * de 12 meses (último completo de cada mês), compressão, verificação, backup manual e
 * restauração assistida. Sem serviço em segundo plano: a interface chama
 * {@link #executarSeDevido()} ao abrir e de tempos em tempos enquanto estiver aberta
 * ("execução pendente ao abrir").
 *
 * <p>Cada backup traz um retrato completo do banco, que é pequeno; o incremental economiza nos
 * PDFs, que são o grosso: traz só os guardados depois do último completo. Assim, restaurar
 * qualquer backup exige no máximo dois arquivos (ele e o seu completo). APROVADO (2026-12-18).
 *
 * <p>Configurar, fazer backup à mão, verificar e restaurar são reservados ao administrador e
 * ao suporte; restaurar exige também a senha.
 *
 * <p>Criptografia obrigatória, com a senha do backup escolhida pelo administrador (mínimo de
 * {@value #MINIMO_DA_SENHA} caracteres): enquanto ela não for definida, nenhum backup é feito e a
 * {@link #situacao} avisa. Esquecida a senha, os backups não abrem em outro computador: não há
 * recuperação. APROVADO (2026-12-18).
 */
public final class ServicoDeBackup {
    private final gestormaterias.aplicacao.portas.RegistroTecnico registro;
    /** Chave da configuração com o caminho completo da pasta de backup. */
    public static final String CHAVE_PASTA = "pasta_backup";
    /** Chave da configuração com a regra de backup ({@link PoliticaDeBackup#paraConfiguracao()}). */
    public static final String CHAVE_POLITICA = "politica_backup";
    /** Dias sem backup concluído a partir dos quais a situação mostra alerta. */
    static final int DIAS_PARA_ALERTA = 2;
    /** Dias depois dos quais um backup da pasta é relido por inteiro (APROVADO, 2026-12-18). */
    public static final int DIAS_ENTRE_VERIFICACOES = 30;
    /**
     * Volume máximo relido por execução da verificação periódica, para não atrasar a abertura
     * (APROVADO, 2026-12-18); o que passar fica para a próxima. Um backup é sempre verificado, mesmo maior.
     */
    public static final long LIMITE_DA_VERIFICACAO = 2L * 1024 * 1024 * 1024;
    /** Dias de guarda das cópias preventivas do banco na pasta de dados (APROVADO, 2026-12-18). */
    public static final int DIAS_DAS_COPIAS_PREVENTIVAS = 90;
    /** Tamanho mínimo da senha do backup, em caracteres. */
    public static final int MINIMO_DA_SENHA = 12;
    private static final DateTimeFormatter NOME =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HHmmss");
    private static final String SEM_SENHA =
            "a senha do backup não foi definida: nenhum backup está sendo feito";
    private static final DateTimeFormatter EXIBICAO = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;
    private final ArmazemDeDocumentos armazem;
    private final CopiasDeSeguranca copias;
    /** Regra usada enquanto nenhuma outra for configurada. */
    private final PoliticaDeBackup padrao;

    public ServicoDeBackup(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            ControleDeAcesso acesso, ArmazemDeDocumentos armazem, CopiasDeSeguranca copias, PoliticaDeBackup politica,
            gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        this.registro = Objects.requireNonNull(registro);
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
        this.armazem = Objects.requireNonNull(armazem);
        this.copias = Objects.requireNonNull(copias);
        this.padrao = Objects.requireNonNull(politica);
    }

    /** Backup gravado e conferido. */
    public record Resultado(ManifestoDeBackup manifesto, Path arquivo, long tamanho, List<Path> removidos,
            List<String> avisos) {
        public Resultado {
            removidos = List.copyOf(removidos);
            avisos = List.copyOf(avisos);
        }
    }

    /** Resultado da execução automática: feito, nada a fazer, ou falha. */
    public record Automatico(Optional<Resultado> feito, Optional<String> falha) {
        static Automatico nada() {
            return new Automatico(Optional.empty(), Optional.empty());
        }
    }

    /**
     * Situação para avisos ao administrador: configuração, atraso, falhas.
     *
     * @param ultimoNaPasta data do backup mais recente encontrado na pasta (vale mesmo depois de
     *     uma restauração, quando o histórico do banco restaurado é anterior ao próprio backup)
     */
    public record Situacao(Optional<Path> pasta, PoliticaDeBackup politica, boolean mesmaUnidade,
            Optional<Instant> senhaDefinidaEm,
            Optional<RegistroDeBackup> ultimoConcluido, Optional<Instant> ultimoNaPasta, Optional<TipoDeBackup> devido,
            List<String> alertas) {
        public Situacao {
            alertas = List.copyOf(alertas);
        }
    }

    /** Conferência de um arquivo da pasta de backup: sem problema quando {@code problema} é nulo. */
    public record Verificacao(Path arquivo, Optional<ManifestoDeBackup> manifesto, String problema) {
        public boolean integro() {
            return problema == null;
        }
    }

    /**
     * Resultado da verificação periódica.
     *
     * @param pendentes backups devidos que ficaram para a próxima execução, pelo limite de volume
     */
    public record VerificacaoPeriodica(int verificados, List<Verificacao> comProblema, int pendentes) {
        public VerificacaoPeriodica {
            comProblema = List.copyOf(comProblema);
        }
    }

    /** Restauração preparada, a aplicar na próxima abertura. */
    public record Preparacao(ManifestoDeBackup manifesto, int pdfsRecuperados) {
    }

    // ------------------------------------------------------------------ configuração

    public Optional<Path> pasta(Sessao sessao) {
        return uow.ler(r -> {
            exigirGestor(r, sessao);
            return pasta(r);
        });
    }

    /**
     * Define a pasta de backup. A pasta precisa existir e aceitar gravação; os backups ficam na
     * subpasta {@value CopiasDeSeguranca#SUBPASTA}. O próximo backup automático é completo se a
     * nova pasta ainda não tiver um.
     *
     * @return {@code true} se a pasta estiver na mesma unidade de disco dos dados (aceita, com aviso)
     */
    public boolean configurarPasta(Sessao sessao, Path pasta) {
        Path nova;
        try {
            nova = pasta.toAbsolutePath().normalize();
        } catch (InvalidPathException | java.io.IOError e) {
            throw new ErroDeDominio("caminho inválido: " + pasta);
        }
        uow.ler(r -> exigirGestor(r, sessao));
        copias.exigirPastaUtilizavel(nova);
        boolean mesma = copias.mesmaUnidadeDosDados(nova);
        uow.executar(r -> {
            Usuario ator = exigirGestor(r, sessao);
            Optional<String> anterior = r.configuracoes().ler(CHAVE_PASTA);
            if (anterior.isPresent() && anterior.get().equals(nova.toString())) {
                throw new ErroDeDominio("esta já é a pasta de backup configurada");
            }
            r.configuracoes().gravar(CHAVE_PASTA, nova.toString(), relogio.agora());
            Map<String, String> depois = new LinkedHashMap<>();
            depois.put("pasta de backup", nova.toString());
            if (mesma) {
                depois.put("aviso", "mesma unidade de disco dos dados");
            }
            auditor.registrar(r, ator, AcaoAuditada.PASTA_DE_BACKUP_CONFIGURADA, ObjetoAuditado.SISTEMA, CHAVE_PASTA,
                    anterior.map(a -> Map.of("pasta de backup", a)).orElse(null), depois, null);
            return null;
        });
        return mesma;
    }

    /** Quando a senha do backup em uso foi definida, se houver. */
    public Optional<Instant> senhaDefinidaEm(Sessao sessao) {
        uow.ler(r -> exigirGestor(r, sessao));
        return copias.senhaDoBackup().map(CopiasDeSeguranca.SenhaDoBackup::definidaEm);
    }

    /**
     * Define ou troca a senha do backup. Exige a senha de quem está entrando. Depois de uma troca,
     * o próximo backup é completo, para que nenhum incremental dependa de um backup de outra senha;
     * os backups já feitos continuam restauráveis neste computador.
     */
    public void definirSenhaDoBackup(Sessao sessao, String senhaDoUsuario, String nova, String confirmacao) {
        Usuario ator = uow.ler(r -> exigirGestor(r, sessao));
        acesso.confirmarSenha(sessao, senhaDoUsuario);
        if (nova == null || nova.isBlank()) {
            throw new ErroDeDominio("informe a senha do backup");
        }
        if (nova.codePointCount(0, nova.length()) < MINIMO_DA_SENHA) {
            throw new ErroDeDominio("a senha do backup precisa ter pelo menos " + MINIMO_DA_SENHA + " caracteres");
        }
        if (!nova.equals(confirmacao)) {
            throw new ErroDeDominio("a confirmação não é igual à senha do backup");
        }
        if (nova.equals(senhaDoUsuario)) {
            throw new ErroDeDominio("a senha do backup não pode ser a mesma senha de entrada no sistema");
        }
        boolean troca = copias.senhaDoBackup().isPresent();
        Instant agora = relogio.agora();
        copias.definirSenhaDoBackup(nova, agora);
        uow.executar(r -> {
            auditor.registrar(r, ator, AcaoAuditada.SENHA_DO_BACKUP_DEFINIDA, ObjetoAuditado.BACKUP, null, null,
                    Map.of("senha do backup", troca ? "trocada" : "definida"),
                    troca ? "o próximo backup será completo" : null);
            return null;
        });
    }

    /**
     * Abre os backups da pasta cifrados com outra senha (feitos em outro computador ou antes de
     * uma troca de senha): a chave fica guardada neste computador e eles passam a ser listados,
     * verificados, restaurados e apagados pela retenção como os demais.
     *
     * @return quantos backups passaram a ser legíveis
     * @throws ErroDeDominio se a senha não abrir nenhum
     */
    public int desbloquear(Sessao sessao, Path outraPasta, String senhaDoBackup) {
        Path pasta = uow.ler(r -> {
            exigirGestor(r, sessao);
            return outraPasta != null ? Optional.of(outraPasta) : pasta(r);
        }).orElseThrow(() -> new ErroDeDominio("escolha antes a pasta de backup"));
        return desbloquear(pasta, senhaDoBackup);
    }

    /** {@link #desbloquear(Sessao, Path, String)} numa instalação nova, sem usuários. */
    public int desbloquearEmInstalacaoNova(Path pasta, String senhaDoBackup) {
        exigirInstalacaoNova();
        return desbloquear(pasta, senhaDoBackup);
    }

    private int desbloquear(Path pasta, String senha) {
        if (senha == null || senha.isEmpty()) {
            throw new ErroDeDominio("informe a senha do backup");
        }
        if (copias.listar(pasta).trancados().isEmpty()) {
            throw new ErroDeDominio("não há backups protegidos por outra senha nesta pasta");
        }
        int abertos = copias.desbloquear(pasta, senha);
        if (abertos == 0) {
            throw new ErroDeDominio("a senha não abre nenhum dos backups desta pasta");
        }
        return abertos;
    }

    /** Regra de backup em uso. */
    public PoliticaDeBackup politica(Sessao sessao) {
        return uow.ler(r -> {
            exigirGestor(r, sessao);
            return politica(r);
        });
    }

    /**
     * Backups da pasta configurada que a nova regra apagaria se a limpeza fosse feita agora (ela
     * só é feita depois do próximo backup bem-sucedido). Para mostrar antes de confirmar a troca.
     */
    public List<Path> previaDaRetencao(Sessao sessao, PoliticaDeBackup nova) {
        Objects.requireNonNull(nova, "nova");
        Optional<Path> pasta = uow.ler(r -> {
            exigirGestor(r, sessao);
            return pasta(r);
        });
        if (pasta.isEmpty()) {
            return List.of();
        }
        Listagem l = copias.listar(pasta.get());
        Set<String> descartar = nova.descartaveis(l.manifestos(), hoje(), calendario.fuso());
        return l.backups().stream().filter(b -> descartar.contains(b.manifesto().id()))
                .map(BackupEncontrado::arquivo).toList();
    }

    /**
     * Troca a regra de backup: intervalo entre completos e retenção. Vale a partir do próximo
     * backup; os antigos que ela não guardar são apagados depois do próximo backup bem-sucedido.
     */
    public void configurarPolitica(Sessao sessao, PoliticaDeBackup nova) {
        Objects.requireNonNull(nova, "nova");
        uow.executar(r -> {
            Usuario ator = exigirGestor(r, sessao);
            PoliticaDeBackup atual = politica(r);
            if (atual.equals(nova)) {
                throw new ErroDeDominio("esta já é a regra de backup em uso");
            }
            r.configuracoes().gravar(CHAVE_POLITICA, nova.paraConfiguracao(), relogio.agora());
            auditor.registrar(r, ator, AcaoAuditada.POLITICA_DE_BACKUP_CONFIGURADA, ObjetoAuditado.SISTEMA,
                    CHAVE_POLITICA, campos(atual), campos(nova), null);
            return null;
        });
    }

    private static Map<String, String> campos(PoliticaDeBackup p) {
        return Auditor.campos("dias entre completos", String.valueOf(p.diasEntreCompletos()),
                "dias de guarda", String.valueOf(p.diasDeRetencao()),
                "meses de guarda", String.valueOf(p.mesesDeRetencao()));
    }

    // ------------------------------------------------------------------ execução

    /**
     * Backup feito à mão. Um incremental sem completo na pasta vira completo.
     *
     * @throws ErroDeDominio se a pasta não estiver configurada ou acessível, ou o backup falhar (a falha fica no histórico)
     */
    public Resultado executarAgora(Sessao sessao, TipoDeBackup tipo) {
        Objects.requireNonNull(tipo, "tipo");
        Usuario ator = uow.ler(r -> exigirGestor(r, sessao));
        return executar(ator, tipo).orElseThrow();
    }

    /**
     * Faz o backup devido hoje, se houver, sem pedir usuário (ação do sistema). Nunca lança
     * exceção: a falha é devolvida e fica no histórico. Sem pasta configurada, não faz nada (a
     * {@link #situacao} avisa).
     */
    public Automatico executarSeDevido() {
        if (uow.ler(ServicoDeBackup::pasta).isEmpty()) {
            return Automatico.nada();
        }
        if (copias.senhaDoBackup().isEmpty()) {
            return new Automatico(Optional.empty(), Optional.of(SEM_SENHA));
        }
        try {
            return new Automatico(executar(null, null), Optional.empty());
        } catch (RuntimeException e) {
            return new Automatico(Optional.empty(), Optional.of(mensagem(e)));
        }
    }

    /** @param pedido tipo pedido; nulo para o devido pela política (pode não haver nenhum) */
    private synchronized Optional<Resultado> executar(Usuario ator, TipoDeBackup pedido) {
        Path pasta = uow.ler(ServicoDeBackup::pasta).orElseThrow(
                () -> new ErroDeDominio("escolha antes a pasta de backup"));
        PoliticaDeBackup politica = uow.ler(this::politica);
        if (copias.senhaDoBackup().isEmpty()) {
            throw new ErroDeDominio("defina antes a senha do backup: nenhum backup é gravado sem criptografia");
        }
        Instant inicio = relogio.agora();
        TipoDeBackup tipo = pedido == null ? TipoDeBackup.COMPLETO : pedido;
        try {
            copias.exigirPastaUtilizavel(pasta);
            Listagem existentes = copias.listar(pasta);
            if (pedido == null) {
                Optional<TipoDeBackup> devido = politica.devido(existentes.manifestos(), hoje(), calendario.fuso());
                if (devido.isEmpty()) {
                    return Optional.empty();
                }
                tipo = devido.get();
            }
            Optional<ManifestoDeBackup> base = PoliticaDeBackup.ultimoCompleto(existentes.manifestos());
            Optional<String> chaveAtual = copias.senhaDoBackup().map(CopiasDeSeguranca.SenhaDoBackup::chave);
            boolean baseDaMesmaSenha = base.flatMap(m -> existentes.backups().stream()
                    .filter(b -> b.manifesto().id().equals(m.id())).findFirst())
                    .map(b -> b.chave().equals(chaveAtual)).orElse(false);
            boolean baseComProblema = base.map(m -> {
                VerificacaoDeBackup v = uow.ler(r -> r.backups().ultimasVerificacoes()).get(m.id());
                return v != null && !v.integro();
            }).orElse(false);
            if (!baseDaMesmaSenha || baseComProblema) {
                // sem completo, o último é de outra senha ou sem criptografia, ou falhou na verificação
                tipo = TipoDeBackup.COMPLETO;
            }
            BackupEncontrado gravado = gravar(pasta, tipo, tipo == TipoDeBackup.INCREMENTAL ? base.get() : null, inicio);
            ManifestoDeBackup m = gravado.manifesto();
            uow.executar(r -> {
                r.backups().registrar(new RegistroDeBackup(m.id(), m.tipo(), m.baseId(), pasta.toString(),
                        gravado.arquivo().getFileName().toString(), inicio, relogio.agora(), true,
                        gravado.tamanhoDoArquivo(), m.documentos().size(), null, ator == null ? null : ator.login()),
                        ator == null ? null : ator.id());
                auditor.registrar(r, ator, AcaoAuditada.BACKUP_REALIZADO, ObjetoAuditado.BACKUP, m.id(), null,
                        Auditor.campos("tipo", m.tipo().descricao(), "arquivo", gravado.arquivo().toString(),
                                "tamanho", tamanho(gravado.tamanhoDoArquivo()),
                                "PDFs no arquivo", String.valueOf(m.contidosAqui().size()),
                                "PDFs no total", String.valueOf(m.documentos().size()),
                                "base", m.baseId() == null ? "-" : m.baseId(),
                                "modo", ator == null ? "automático" : "manual"),
                        null);
                return null;
            });
            List<String> avisos = new ArrayList<>();
            List<Path> removidos = new ArrayList<>();
            try {
                removidos.addAll(aplicarRetencao(pasta, politica));
            } catch (RuntimeException e) {
                avisos.add("backup concluído, mas a limpeza dos antigos falhou: " + mensagem(e));
                registro.erro("backup.limpeza_falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("backup", m.id()), e);
            }
            registro.info("backup.concluido", gestormaterias.aplicacao.portas.RegistroTecnico.dados("backup", m.id(), "tipo", m.tipo().name().toLowerCase(),
                    "modo", ator == null ? "automatico" : "manual", "bytes", gravado.tamanhoDoArquivo(),
                    "pdfs_no_arquivo", m.contidosAqui().size(), "removidos", removidos.size(),
                    "ms", java.time.Duration.between(inicio, relogio.agora()).toMillis()));
            if (copias.mesmaUnidadeDosDados(pasta)) {
                avisos.add("a pasta de backup está na mesma unidade de disco dos dados: não protege contra falha do disco");
            }
            return Optional.of(new Resultado(m, gravado.arquivo(), gravado.tamanhoDoArquivo(), removidos, avisos));
        } catch (RuntimeException e) {
            registro.erro("backup.falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("tipo", tipo.name().toLowerCase(),
                    "modo", ator == null ? "automatico" : "manual"), e);
            registrarFalha(ator, tipo, pasta, inicio, e);
            throw e;
        }
    }

    private BackupEncontrado gravar(Path pasta, TipoDeBackup tipo, ManifestoDeBackup base, Instant inicio) {
        RetratoDoBanco retrato = copias.retratar();
        try {
            String id = UUID.randomUUID().toString();
            Set<String> naBase = base == null ? Set.of()
                    : base.documentos().stream().map(DocumentoNoBackup::hash).collect(Collectors.toSet());
            List<DocumentoNoBackup> docs = retrato.documentos().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(e -> new DocumentoNoBackup(e.getKey(), e.getValue(),
                            naBase.contains(e.getKey()) ? base.id() : id))
                    .toList();
            ManifestoDeBackup m = new ManifestoDeBackup(id, tipo, inicio, base == null ? null : base.id(),
                    retrato.versao(), retrato.sha256(), retrato.tamanho(), docs);
            String nome = NOME.format(calendario.local(inicio)) + " " + tipo.descricao();
            return copias.gravar(pasta, nome, m, retrato, armazem::caminho);
        } finally {
            copias.descartar(retrato);
        }
    }

    private List<Path> aplicarRetencao(Path pasta, PoliticaDeBackup politica) {
        Listagem l = copias.listar(pasta);
        Set<String> descartar = politica.descartaveis(l.manifestos(), hoje(), calendario.fuso());
        List<Path> removidos = new ArrayList<>();
        for (BackupEncontrado b : l.backups()) {
            if (descartar.contains(b.manifesto().id())) {
                copias.apagar(b);
                removidos.add(b.arquivo());
            }
        }
        if (!removidos.isEmpty()) {
            uow.executar(r -> {
                auditor.registrar(r, null, AcaoAuditada.BACKUPS_REMOVIDOS, ObjetoAuditado.BACKUP, null, null,
                        Map.of("arquivos", removidos.stream().map(p -> p.getFileName().toString())
                                .collect(Collectors.joining("; "))),
                        "retenção: " + politica.diasDeRetencao() + " dias e " + politica.mesesDeRetencao() + " meses");
                return null;
            });
        }
        return removidos;
    }

    private void registrarFalha(Usuario ator, TipoDeBackup tipo, Path pasta, Instant inicio, RuntimeException e) {
        try {
            uow.executar(r -> {
                r.backups().registrar(new RegistroDeBackup(null, tipo, null, pasta.toString(), null, inicio,
                        relogio.agora(), false, 0, 0, mensagem(e), ator == null ? null : ator.login()),
                        ator == null ? null : ator.id());
                return null;
            });
        } catch (RuntimeException falhaAoRegistrar) {
            e.addSuppressed(falhaAoRegistrar);
        }
    }

    // ------------------------------------------------------------------ consulta e verificação

    public Situacao situacao(Sessao sessao) {
        record Lido(Optional<Path> pasta, PoliticaDeBackup politica, List<RegistroDeBackup> recentes,
                Optional<RegistroDeBackup> ultimo, Map<String, VerificacaoDeBackup> verificacoes) {
        }
        Lido lido = uow.ler(r -> {
            exigirGestor(r, sessao);
            return new Lido(pasta(r), politica(r), r.backups().recentes(1), r.backups().ultimoConcluido(),
                    r.backups().ultimasVerificacoes());
        });
        List<String> alertas = new ArrayList<>();
        boolean mesma = false;
        Optional<TipoDeBackup> devido = Optional.empty();
        Optional<Instant> naPasta = Optional.empty();
        Optional<Instant> senha = copias.senhaDoBackup().map(CopiasDeSeguranca.SenhaDoBackup::definidaEm);
        if (senha.isEmpty()) {
            alertas.add(SEM_SENHA + " (defina-a no menu de backup)");
        }
        if (lido.pasta().isEmpty()) {
            alertas.add("nenhuma pasta de backup configurada: os dados não estão protegidos");
        } else {
            Path pasta = lido.pasta().get();
            mesma = copias.mesmaUnidadeDosDados(pasta);
            if (mesma) {
                alertas.add("a pasta de backup está na mesma unidade de disco dos dados: não protege contra falha do disco");
            }
            try {
                Listagem l = copias.listar(pasta);
                devido = lido.politica().devido(l.manifestos(), hoje(), calendario.fuso());
                naPasta = l.manifestos().stream().map(ManifestoDeBackup::criadoEm).max(Instant::compareTo);
                if (!l.ilegiveis().isEmpty()) {
                    alertas.add(l.ilegiveis().size() + " arquivo(s) ilegível(is) na pasta de backup (use a verificação)");
                }
                for (BackupEncontrado b : l.backups()) {
                    VerificacaoDeBackup v = lido.verificacoes().get(b.manifesto().id());
                    if (v != null && !v.integro()) {
                        alertas.add("o backup " + b.arquivo().getFileName() + " falhou na verificação de "
                                + EXIBICAO.format(calendario.local(v.verificadoEm())) + ": " + v.problema());
                    }
                }
                if (!l.trancados().isEmpty()) {
                    alertas.add(l.trancados().size() + " backup(s) da pasta protegido(s) por outra senha: "
                            + "só abrem com aquela senha");
                }
            } catch (ErroDeDominio e) {
                alertas.add("pasta de backup inacessível: " + e.getMessage());
            }
        }
        lido.recentes().stream().findFirst().filter(r -> !r.concluido()).ifPresent(f -> alertas.add(
                "o último backup falhou em " + EXIBICAO.format(calendario.local(f.concluidoEm())) + ": " + f.mensagem()));
        if (lido.pasta().isPresent()) {
            Optional<Instant> ultimo = Stream.concat(lido.ultimo().map(RegistroDeBackup::concluidoEm).stream(),
                    naPasta.stream()).max(Instant::compareTo);
            if (ultimo.isEmpty()) {
                alertas.add("nenhum backup concluído até agora");
            } else {
                long dias = ChronoUnit.DAYS.between(calendario.local(ultimo.get()).toLocalDate(), hoje());
                if (dias >= DIAS_PARA_ALERTA) {
                    alertas.add("o último backup concluído tem " + dias + " dias");
                }
            }
        }
        return new Situacao(lido.pasta(), lido.politica(), mesma, senha, lido.ultimo(), naPasta, devido, alertas);
    }

    public List<RegistroDeBackup> historico(Sessao sessao, int limite) {
        return uow.ler(r -> {
            exigirGestor(r, sessao);
            return r.backups().recentes(limite);
        });
    }

    /** Backups da pasta configurada (ou de outra pasta, para restaurar de outro disco). */
    public Listagem listar(Sessao sessao, Path outraPasta) {
        Path pasta = uow.ler(r -> {
            exigirGestor(r, sessao);
            return outraPasta != null ? Optional.of(outraPasta) : pasta(r);
        }).orElseThrow(() -> new ErroDeDominio("escolha antes a pasta de backup"));
        return copias.listar(pasta);
    }

    /**
     * Confere todos os backups da pasta configurada, lendo cada arquivo por inteiro. O resultado
     * de cada um fica no histórico de verificações.
     */
    public List<Verificacao> verificar(Sessao sessao) {
        Listagem l = listar(sessao, null);
        Usuario ator = uow.ler(r -> exigirGestor(r, sessao));
        List<Verificacao> v = new ArrayList<>();
        for (BackupEncontrado b : l.backups()) {
            v.add(verificarUm(b, l, ator));
        }
        l.ilegiveis().forEach(i -> v.add(new Verificacao(i.arquivo(), Optional.empty(), i.problema())));
        l.trancados().forEach(t -> v.add(new Verificacao(t.arquivo(), Optional.empty(),
                "protegido por outra senha: informe-a para verificar")));
        return v;
    }

    /**
     * Verificação periódica, sem pedir usuário (ação do sistema): relê por inteiro os backups da
     * pasta que não são conferidos há {@value #DIAS_ENTRE_VERIFICACOES} dias (a gravação conta como
     * conferência), do mais antigo ao mais novo, até {@link #LIMITE_DA_VERIFICACAO} bytes por
     * execução. Como o backup automático, é chamada ao abrir e de tempos em tempos; nunca lança
     * exceção.
     *
     * @return vazio se não havia nada a verificar ou a pasta não está acessível
     */
    public Optional<VerificacaoPeriodica> verificarSeDevido() {
        try {
            Optional<Path> pasta = uow.ler(ServicoDeBackup::pasta);
            if (pasta.isEmpty()) {
                return Optional.empty();
            }
            Listagem l = copias.listar(pasta.get());
            Map<String, VerificacaoDeBackup> ultimas = uow.ler(r -> r.backups().ultimasVerificacoes());
            Instant limite = relogio.agora().minus(java.time.Duration.ofDays(DIAS_ENTRE_VERIFICACOES));
            List<BackupEncontrado> devidos = l.backups().stream()
                    .filter(b -> !conferidoEm(b, ultimas).isAfter(limite))
                    .sorted(java.util.Comparator.comparing((BackupEncontrado b) -> conferidoEm(b, ultimas)))
                    .toList();
            if (devidos.isEmpty()) {
                return Optional.empty();
            }
            long lido = 0;
            int feitos = 0;
            List<Verificacao> problemas = new ArrayList<>();
            for (BackupEncontrado b : devidos) {
                if (feitos > 0 && lido + b.tamanhoDoArquivo() > LIMITE_DA_VERIFICACAO) {
                    break;
                }
                Verificacao v = verificarUm(b, l, null);
                if (!v.integro()) {
                    problemas.add(v);
                }
                lido += b.tamanhoDoArquivo();
                feitos++;
            }
            return Optional.of(new VerificacaoPeriodica(feitos, problemas, devidos.size() - feitos));
        } catch (RuntimeException e) {
            registro.aviso("backup.verificacao_nao_feita", gestormaterias.aplicacao.portas.RegistroTecnico.dados("erro", e.getMessage()));
            return Optional.empty(); // pasta inacessível: a situação já avisa
        }
    }

    /** Última conferência: a verificação mais recente ou, sem nenhuma, a gravação (que confere o arquivo). */
    private static Instant conferidoEm(BackupEncontrado b, Map<String, VerificacaoDeBackup> ultimas) {
        VerificacaoDeBackup v = ultimas.get(b.manifesto().id());
        Instant criado = b.manifesto().criadoEm();
        return v != null && v.verificadoEm().isAfter(criado) ? v.verificadoEm() : criado;
    }

    private Verificacao verificarUm(BackupEncontrado b, Listagem l, Usuario ator) {
        String problema = null;
        try {
            copias.verificar(b);
            if (b.manifesto().baseId() != null) {
                PoliticaDeBackup.cadeia(b.manifesto(), l.manifestos());
            }
        } catch (ErroDeDominio e) {
            problema = e.getMessage();
            registro.aviso("backup.com_problema", gestormaterias.aplicacao.portas.RegistroTecnico.dados("backup", b.manifesto().id(),
                    "modo", ator == null ? "periodica" : "manual", "erro", problema));
        }
        String p = problema;
        uow.executar(r -> {
            r.backups().registrarVerificacao(new VerificacaoDeBackup(b.manifesto().id(),
                    b.arquivo().getFileName().toString(), relogio.agora(), p == null, p,
                    ator == null ? null : ator.login()), ator == null ? null : ator.id());
            if (p != null) {
                auditor.registrar(r, ator, AcaoAuditada.BACKUP_COM_PROBLEMA, ObjetoAuditado.BACKUP, b.manifesto().id(),
                        null, Auditor.campos("arquivo", b.arquivo().toString(), "problema", p,
                                "modo", ator == null ? "verificação periódica" : "verificação manual"),
                        null);
            }
            return null;
        });
        return new Verificacao(b.arquivo(), Optional.of(b.manifesto()), problema);
    }

    // ------------------------------------------------------------------ cópias preventivas

    /** Cópias do banco feitas antes de atualizar o aplicativo e antes de restaurar, da mais antiga à mais recente. */
    public List<CopiasDeSeguranca.CopiaPreventiva> copiasPreventivas(Sessao sessao) {
        uow.ler(r -> exigirGestor(r, sessao));
        return copias.copiasPreventivas();
    }

    /**
     * Limpeza automática das cópias preventivas (ação do sistema), chamada ao abrir: apaga as que
     * têm mais de {@value #DIAS_DAS_COPIAS_PREVENTIVAS} dias, mas nunca a mais recente de cada tipo
     * e nunca uma que não tenha um backup concluído depois dela (o que ela guarda ainda não está em
     * nenhum backup). Nada é feito com uma restauração agendada. Nunca lança exceção.
     *
     * @return as cópias apagadas
     */
    public List<CopiasDeSeguranca.CopiaPreventiva> limparCopiasPreventivas() {
        try {
            if (copias.restauracaoAgendada()) {
                return List.of();
            }
            Optional<Instant> ultimoBackup = uow.ler(r -> r.backups().ultimoConcluido())
                    .map(RegistroDeBackup::concluidoEm);
            if (ultimoBackup.isEmpty()) {
                return List.of();
            }
            Instant limite = relogio.agora().minus(java.time.Duration.ofDays(DIAS_DAS_COPIAS_PREVENTIVAS));
            List<CopiasDeSeguranca.CopiaPreventiva> todas = copias.copiasPreventivas();
            List<CopiasDeSeguranca.CopiaPreventiva> apagadas = new ArrayList<>();
            for (boolean restauracao : new boolean[] {false, true}) {
                List<CopiasDeSeguranca.CopiaPreventiva> doTipo = todas.stream()
                        .filter(c -> c.antesDaRestauracao() == restauracao).toList();
                for (int i = 0; i < doTipo.size() - 1; i++) { // a última (mais recente) fica sempre
                    CopiasDeSeguranca.CopiaPreventiva c = doTipo.get(i);
                    if (c.feitaEm().isBefore(limite) && ultimoBackup.get().isAfter(c.feitaEm())) {
                        copias.apagarCopiaPreventiva(c);
                        apagadas.add(c);
                    }
                }
            }
            if (!apagadas.isEmpty()) {
                uow.executar(r -> {
                    auditor.registrar(r, null, AcaoAuditada.COPIAS_PREVENTIVAS_REMOVIDAS, ObjetoAuditado.BACKUP, null,
                            null, Map.of("cópias", apagadas.stream()
                                    .map(c -> c.descricao() + ": " + c.caminho().getFileName())
                                    .collect(Collectors.joining("; "))),
                            "mais de " + DIAS_DAS_COPIAS_PREVENTIVAS + " dias, com backup concluído depois");
                    return null;
                });
            }
            return apagadas;
        } catch (RuntimeException e) {
            registro.erro("backup.limpeza_das_copias_preventivas_falhou", null, e);
            return List.of(); // tenta de novo na próxima abertura
        }
    }

    // ------------------------------------------------------------------ restauração

    /**
     * Prepara a restauração do backup escolhido: confere os arquivos, extrai e confere o banco,
     * recoloca na guarda interna os PDFs que faltarem e agenda a troca do banco para a próxima
     * abertura do aplicativo. Até lá, nada muda nos dados em uso.
     *
     * @param pasta pasta onde estão os backups (nula para a configurada)
     */
    public Preparacao prepararRestauracao(Sessao sessao, String senha, Path pasta, String backupId) {
        Usuario ator = uow.ler(r -> exigirGestor(r, sessao));
        acesso.confirmarSenha(sessao, senha);
        Path origem = pasta != null ? pasta : uow.ler(ServicoDeBackup::pasta)
                .orElseThrow(() -> new ErroDeDominio("escolha antes a pasta de backup"));
        return preparar(origem, backupId, ator);
    }

    /** Backups disponíveis numa pasta, para restaurar numa instalação nova (sem usuários). */
    public Listagem listarParaInstalacaoNova(Path pasta) {
        exigirInstalacaoNova();
        return copias.listar(pasta);
    }

    /**
     * Restauração numa instalação nova, antes de criar qualquer conta: recupera os dados depois
     * de perder o computador. Só é permitida enquanto o banco não tiver usuários.
     */
    public Preparacao prepararRestauracaoEmInstalacaoNova(Path pasta, String backupId) {
        exigirInstalacaoNova();
        return preparar(pasta, backupId, null);
    }

    public void cancelarRestauracao(Sessao sessao) {
        uow.executar(r -> {
            Usuario ator = exigirGestor(r, sessao);
            if (!copias.restauracaoAgendada()) {
                throw new ErroDeDominio("não há restauração agendada");
            }
            copias.cancelarRestauracaoAgendada();
            auditor.registrar(r, ator, AcaoAuditada.RESTAURACAO_CANCELADA, ObjetoAuditado.BACKUP, null, null, null, null);
            return null;
        });
    }

    public boolean restauracaoAgendada() {
        return copias.restauracaoAgendada();
    }

    private Preparacao preparar(Path pasta, String backupId, Usuario ator) {
        Listagem l = copias.listar(pasta);
        BackupEncontrado escolhido = l.backups().stream().filter(b -> b.manifesto().id().equals(backupId)).findFirst()
                .orElseThrow(() -> new RegistroInexistente("backup não encontrado na pasta: " + backupId));
        List<ManifestoDeBackup> cadeia = PoliticaDeBackup.cadeia(escolhido.manifesto(), l.manifestos());
        Map<String, BackupEncontrado> porId = new LinkedHashMap<>();
        for (ManifestoDeBackup m : cadeia) {
            BackupEncontrado b = l.backups().stream().filter(x -> x.manifesto().id().equals(m.id())).findFirst()
                    .orElseThrow();
            copias.verificar(b);
            porId.put(m.id(), b);
        }
        ManifestoDeBackup m = escolhido.manifesto();
        RetratoDoBanco banco = copias.extrairBanco(escolhido);
        try {
            Set<String> doManifesto = m.documentos().stream().map(DocumentoNoBackup::hash).collect(Collectors.toSet());
            if (!banco.documentos().keySet().equals(doManifesto)) {
                throw new BackupInvalido("o banco do backup e o manifesto não registram os mesmos PDFs");
            }
            Map<String, Set<String>> faltantes = new LinkedHashMap<>();
            for (DocumentoNoBackup d : m.documentos()) {
                if (!presente(d.hash())) {
                    faltantes.computeIfAbsent(d.origemId(), k -> new java.util.HashSet<>()).add(d.hash());
                }
            }
            int recuperados = 0;
            for (Map.Entry<String, Set<String>> f : faltantes.entrySet()) {
                copias.extrairDocumentos(porId.get(f.getKey()), f.getValue(), armazem::novoTemporario,
                        this::recolocar);
                recuperados += f.getValue().size();
            }
            int pdfsRecolocados = recuperados;
            Map<String, String> info = new LinkedHashMap<>();
            info.put("backup_id", m.id());
            info.put("backup_tipo", m.tipo().descricao());
            info.put("backup_criado_em", m.criadoEm().toString());
            info.put("backup_arquivo", escolhido.arquivo().toString());
            info.put("solicitado_por", ator == null ? "(instalação nova, sem usuários)" : ator.login());
            info.put("agendada_em", relogio.agora().toString());
            if (ator != null) {
                uow.executar(r -> {
                    auditor.registrar(r, ator, AcaoAuditada.RESTAURACAO_AGENDADA, ObjetoAuditado.BACKUP, m.id(), null,
                            Auditor.campos("backup de", EXIBICAO.format(calendario.local(m.criadoEm())),
                                    "arquivo", escolhido.arquivo().toString(),
                                    "PDFs recolocados na guarda", String.valueOf(pdfsRecolocados)),
                            null);
                    return null;
                });
            }
            copias.agendarRestauracao(banco, info);
            return new Preparacao(m, pdfsRecolocados);
        } catch (RuntimeException e) {
            copias.descartar(banco);
            throw e;
        }
    }

    /**
     * Registra, no banco já restaurado, a restauração aplicada na abertura, e marca todas as
     * cópias externas como pendentes, para reconciliar a pasta externa com o banco restaurado.
     */
    public void registrarRestauracao(Map<String, String> informacoes) {
        uow.executar(r -> {
            auditor.registrar(r, null, AcaoAuditada.BACKUP_RESTAURADO, ObjetoAuditado.BACKUP,
                    informacoes.get("backup_id"), null, informacoes,
                    "solicitada por " + informacoes.getOrDefault("solicitado_por", "?"));
            r.copiasExternas().marcarTodasPendentes("conferência depois da restauração de backup", relogio.agora());
            return null;
        });
    }

    /** Recoloca na guarda interna um PDF extraído do backup, conferindo o conteúdo. */
    private void recolocar(String hash, Path tmp) {
        try {
            ArmazemDeDocumentos.Recebido recebido = armazem.adotar(tmp);
            if (!recebido.hash().equals(hash)) {
                throw new BackupInvalido("um PDF do backup não confere com o manifesto: " + hash);
            }
            armazem.promover(recebido);
        } finally {
            armazem.descartar(new ArmazemDeDocumentos.Recebido(hash, 0, tmp)); // sobra, se houver
        }
        if (!presente(hash)) {
            throw new ErroDeDominio("o PDF " + hash + " da guarda interna foi alterado fora do sistema e "
                    + "não pode ser substituído; procure o suporte");
        }
    }

    private boolean presente(String hash) {
        try {
            armazem.conferir(hash);
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ utilidades

    private void exigirInstalacaoNova() {
        if (uow.ler(r -> r.usuarios().existeAlgum())) {
            throw new AcessoNegado("esta instalação já tem usuários; entre como administrador para restaurar");
        }
    }

    private Usuario exigirGestor(Repositorios r, Sessao sessao) {
        Usuario u = acesso.operante(r, sessao);
        if (!u.papel().gestor()) {
            throw new AcessoNegado("somente administrador ou suporte pode cuidar do backup");
        }
        return u;
    }

    /** Regra configurada; a padrão se não houver ou se a gravada estiver ilegível (nunca deixa de fazer backup). */
    private PoliticaDeBackup politica(Repositorios r) {
        return r.configuracoes().ler(CHAVE_POLITICA).flatMap(t -> {
            try {
                return Optional.of(PoliticaDeBackup.deConfiguracao(t));
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }).orElse(padrao);
    }

    private static Optional<Path> pasta(Repositorios r) {
        return r.configuracoes().ler(CHAVE_PASTA).map(Path::of);
    }

    private LocalDate hoje() {
        return calendario.local(relogio.agora()).toLocalDate();
    }

    private static String mensagem(RuntimeException e) {
        return e instanceof ErroDeDominio ? e.getMessage() : e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    public static String tamanho(long bytes) {
        if (bytes < 1024 * 1024) {
            return String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0).replace('.', ',');
        }
        return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024)).replace('.', ',');
    }
}
