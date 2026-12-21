package gestormaterias.aplicacao.externa;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.ArquivosExternos;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.externa.ArquivoExterno;
import gestormaterias.dominio.externa.CaminhosExternos;
import gestormaterias.dominio.externa.EstadoDaCopia;
import gestormaterias.dominio.externa.SituacaoDaCopia;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.materias.Materia;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Cópia externa na pasta de fácil acesso (§5): só a versão vigente de cada matéria protocolada,
 * para o upload manual no site e no sistema de tramitação.
 *
 * <p>Funciona como um diário: a operação que muda a matéria (protocolo, correção, cancelamento)
 * marca a cópia como pendente na mesma transação; depois de confirmada, a cópia é feita. Se
 * falhar, ou se o aplicativo for fechado no meio, a matéria continua pendente e a cópia é
 * repetida na próxima abertura ou na verificação. Cada passo é idempotente.
 *
 * <p>O sistema só substitui ou apaga um arquivo que ele mesmo gravou e que continua com o mesmo
 * conteúdo. Um arquivo desconhecido no lugar, ou alterado fora do sistema, deixa a matéria em
 * conflito; a restauração renomeia esse arquivo para "(arquivo anterior)" e grava a cópia certa
 * (AC14). Nada é apagado sem ter sido gravado pelo sistema.
 */
public final class ServicoDeCopiaExterna {
    private final gestormaterias.aplicacao.portas.RegistroTecnico registro;
    /** Chave da configuração com o caminho completo da pasta externa. */
    public static final String CHAVE_PASTA = "pasta_externa";
    static final String SEM_PASTA = "pasta externa não configurada";

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;
    private final ArmazemDeDocumentos armazem;
    private final ArquivosExternos arquivos;

    public ServicoDeCopiaExterna(UnidadeDeTrabalho uow, Relogio relogio, ControleDeAcesso acesso,
            ArmazemDeDocumentos armazem, ArquivosExternos arquivos, gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        this.registro = Objects.requireNonNull(registro);
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
        this.armazem = Objects.requireNonNull(armazem);
        this.arquivos = Objects.requireNonNull(arquivos);
    }

    /** Resultado de uma rodada de cópias: quantas ficaram em dia e as que precisam de atenção. */
    public record Resumo(int emDia, List<SituacaoDaCopia> comProblema) {
        public Resumo {
            comProblema = List.copyOf(comProblema);
        }
    }

    /** Situação da cópia de uma matéria, com os caminhos completos dos arquivos gravados. */
    public record CopiaExterna(Optional<SituacaoDaCopia> situacao, List<Path> arquivos) {
        public CopiaExterna {
            arquivos = List.copyOf(arquivos);
        }
    }

    // ------------------------------------------------------------------ configuração

    public Optional<Path> pasta(Sessao sessao) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return pasta(r);
        });
    }

    /**
     * Define a pasta externa (administrador ou suporte). Os arquivos da pasta anterior ficam
     * onde estão; todas as matérias são copiadas para a nova.
     */
    public Resumo configurarPasta(Sessao sessao, Path pasta) {
        Path nova;
        try {
            nova = pasta.toAbsolutePath().normalize();
        } catch (InvalidPathException | java.io.IOError e) {
            throw new ErroDeDominio("caminho inválido: " + pasta);
        }
        uow.ler(r -> exigirGestor(r, sessao));
        arquivos.exigirPastaUtilizavel(nova);
        uow.executar(r -> {
            Usuario ator = exigirGestor(r, sessao);
            Optional<String> anterior = r.configuracoes().ler(CHAVE_PASTA);
            if (anterior.isPresent() && anterior.get().equals(nova.toString())) {
                throw new ErroDeDominio("esta já é a pasta externa configurada");
            }
            r.configuracoes().gravar(CHAVE_PASTA, nova.toString(), relogio.agora());
            r.copiasExternas().esquecerTodos();
            r.copiasExternas().marcarTodasPendentes(null, relogio.agora());
            Map<String, String> antes = new LinkedHashMap<>();
            anterior.ifPresent(a -> antes.put("pasta externa", a));
            auditor.registrar(r, ator, AcaoAuditada.PASTA_EXTERNA_CONFIGURADA, ObjetoAuditado.SISTEMA, CHAVE_PASTA,
                    antes.isEmpty() ? null : antes, Map.of("pasta externa", nova.toString()), null);
            return null;
        });
        return sincronizarPendentes();
    }

    // ------------------------------------------------------------------ diário

    /** Marca a cópia da matéria como pendente, na transação da operação que a alterou. */
    public void marcarPendente(Repositorios r, String materiaId) {
        r.copiasExternas().marcar(new SituacaoDaCopia(materiaId, EstadoDaCopia.PENDENTE, null, relogio.agora()));
    }

    /**
     * Faz a cópia da matéria, depois de confirmada a operação que a alterou. Nunca falha: um
     * problema fica registrado na situação devolvida.
     */
    public SituacaoDaCopia copiarSemFalhar(String materiaId) {
        try {
            return sincronizar(materiaId, false, new ArrayList<>());
        } catch (RuntimeException e) {
            registro.erro("copia_externa.falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("materia", materiaId), e);
            SituacaoDaCopia s = new SituacaoDaCopia(materiaId, EstadoDaCopia.PENDENTE, falha(e), relogio.agora());
            try {
                uow.executar(r -> {
                    r.copiasExternas().marcar(s);
                    return null;
                });
            } catch (RuntimeException ignorada) {
                // continua pendente desde a transação da operação
            }
            return s;
        }
    }

    /** Repete as cópias pendentes (na abertura do aplicativo e depois de trocar a pasta). */
    public Resumo sincronizarPendentes() {
        boolean temPasta = uow.ler(r -> pasta(r).isPresent());
        List<String> ids = uow.ler(r -> r.copiasExternas().pendentes());
        if (!temPasta) {
            return new Resumo(0, uow.ler(r -> r.copiasExternas().comProblema()));
        }
        return rodada(ids);
    }

    // ------------------------------------------------------------------ verificação e restauração

    /**
     * Confere a pasta externa de todas as matérias (AC14): grava o que falta ou está
     * desatualizado e aponta os conflitos, sem sobrescrever arquivos desconhecidos.
     */
    public Resumo verificar(Sessao sessao) {
        uow.ler(r -> exigirPastaConfigurada(r, sessao));
        return rodada(uow.ler(r -> r.copiasExternas().todasAsMaterias()));
    }

    /**
     * Resolve o conflito da matéria: o arquivo desconhecido ou alterado é renomeado para
     * "(arquivo anterior)", sem ser apagado, e a cópia certa é gravada. Fica na auditoria.
     */
    public SituacaoDaCopia restaurar(Sessao sessao, String materiaId) {
        uow.ler(r -> {
            exigirPastaConfigurada(r, sessao);
            r.materias().buscar(materiaId).orElseThrow(() -> new RegistroInexistente("matéria não encontrada"));
            return null;
        });
        List<String> afastados = new ArrayList<>();
        SituacaoDaCopia s = copiarComAfastamento(materiaId, afastados);
        uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.EXPORTAR);
            Map<String, String> depois = new LinkedHashMap<>();
            depois.put("cópia externa", s.estado().descricao());
            if (!afastados.isEmpty()) {
                depois.put("arquivos renomeados", String.join("; ", afastados));
            }
            s.detalheOpcional().ifPresent(d -> depois.put("detalhe", d));
            auditor.registrar(r, ator, AcaoAuditada.COPIA_EXTERNA_RESTAURADA, ObjetoAuditado.MATERIA, materiaId,
                    null, depois, null);
            return null;
        });
        return s;
    }

    private SituacaoDaCopia copiarComAfastamento(String materiaId, List<String> afastados) {
        try {
            return sincronizar(materiaId, true, afastados);
        } catch (RuntimeException e) {
            registro.erro("copia_externa.restauracao_falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("materia", materiaId), e);
            SituacaoDaCopia s = new SituacaoDaCopia(materiaId, EstadoDaCopia.PENDENTE, falha(e), relogio.agora());
            uow.executar(r -> {
                r.copiasExternas().marcar(s);
                return null;
            });
            return s;
        }
    }

    // ------------------------------------------------------------------ consulta

    public CopiaExterna consultar(Sessao sessao, String materiaId) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            Optional<Path> raiz = pasta(r);
            List<Path> caminhos = raiz.isEmpty() ? List.of()
                    : r.copiasExternas().arquivos(materiaId).stream()
                            .map(a -> arquivos.resolver(raiz.get(), a.caminho())).toList();
            return new CopiaExterna(r.copiasExternas().situacao(materiaId), caminhos);
        });
    }

    public List<SituacaoDaCopia> comProblema(Sessao sessao) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return r.copiasExternas().comProblema();
        });
    }

    // ------------------------------------------------------------------ núcleo

    private Resumo rodada(List<String> ids) {
        int emDia = 0;
        List<SituacaoDaCopia> problemas = new ArrayList<>();
        for (String id : ids) {
            SituacaoDaCopia s = copiarSemFalhar(id);
            if (s.estado() == EstadoDaCopia.EM_DIA) {
                emDia++;
            } else {
                problemas.add(s);
            }
        }
        return new Resumo(emDia, problemas);
    }

    private record Plano(Path raiz, Map<String, String> desejados, Map<String, ArquivoExterno> registrados,
            Map<String, String> ocupados) {}

    /**
     * Leva a pasta externa ao estado desejado para a matéria. Cada arquivo gravado ou apagado é
     * registrado logo em seguida; se o processo parar no meio, a próxima rodada reconhece o que já
     * foi feito pelo conteúdo (SHA-256) e continua.
     */
    private synchronized SituacaoDaCopia sincronizar(String materiaId, boolean afastar, List<String> afastados) {
        Plano p = uow.ler(r -> {
            Materia m = r.materias().buscar(materiaId)
                    .orElseThrow(() -> new RegistroInexistente("matéria não encontrada"));
            Path raiz = pasta(r).orElse(null);
            Map<String, String> desejados = CaminhosExternos.desejados(m);
            Map<String, ArquivoExterno> registrados = new LinkedHashMap<>();
            for (ArquivoExterno a : r.copiasExternas().arquivos(materiaId)) {
                registrados.put(chave(a.caminho()), a);
            }
            Map<String, String> ocupados = new LinkedHashMap<>();
            for (String caminho : desejados.keySet()) {
                r.copiasExternas().arquivo(caminho).filter(a -> !a.materiaId().equals(materiaId))
                        .ifPresent(a -> ocupados.put(caminho, identificacao(r, a.materiaId())));
            }
            return new Plano(raiz, desejados, registrados, ocupados);
        });
        if (p.raiz() == null) {
            return marcar(materiaId, EstadoDaCopia.PENDENTE, SEM_PASTA);
        }
        if (!arquivos.disponivel(p.raiz())) {
            return marcar(materiaId, EstadoDaCopia.PENDENTE, "a pasta externa não foi encontrada: " + p.raiz());
        }
        List<String> conflitos = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        for (Map.Entry<String, String> e : p.desejados().entrySet()) {
            String caminho = e.getKey();
            String hash = e.getValue();
            if (p.ocupados().containsKey(caminho)) {
                conflitos.add(caminho + " já é a cópia da matéria " + p.ocupados().get(caminho));
                continue;
            }
            Optional<String> noDisco = arquivos.sha256(p.raiz(), caminho);
            ArquivoExterno registrado = p.registrados().get(chave(caminho));
            if (noDisco.isPresent() && noDisco.get().equals(hash)) {
                if (registrado == null || !registrado.sha256().equals(hash) || !registrado.caminho().equals(caminho)) {
                    registrar(caminho, materiaId, hash);
                }
                continue;
            }
            boolean nosso = noDisco.isEmpty() || registrado != null && registrado.sha256().equals(noDisco.get());
            if (!nosso) {
                if (!afastar) {
                    conflitos.add("já existe " + caminho + " com conteúdo que não foi gravado pelo sistema"
                            + " ou foi alterado fora dele");
                    continue;
                }
                afastados.add(arquivos.afastar(p.raiz(), caminho));
            }
            arquivos.gravar(p.raiz(), caminho, armazem.caminho(hash), hash);
            registrar(caminho, materiaId, hash);
        }
        for (ArquivoExterno a : p.registrados().values()) {
            if (p.desejados().keySet().stream().anyMatch(d -> chave(d).equals(chave(a.caminho())))) {
                continue;
            }
            Optional<String> noDisco = arquivos.sha256(p.raiz(), a.caminho());
            if (noDisco.isPresent()) {
                if (noDisco.get().equals(a.sha256())) {
                    arquivos.apagar(p.raiz(), a.caminho());
                } else {
                    avisos.add(a.caminho() + " foi alterado fora do sistema e não foi apagado");
                }
            }
            uow.executar(r -> {
                r.copiasExternas().esquecer(a.caminho());
                return null;
            });
        }
        List<String> detalhes = new ArrayList<>(conflitos);
        detalhes.addAll(avisos);
        return marcar(materiaId, conflitos.isEmpty() ? EstadoDaCopia.EM_DIA : EstadoDaCopia.CONFLITO,
                String.join("; ", detalhes));
    }

    private void registrar(String caminho, String materiaId, String hash) {
        uow.executar(r -> {
            r.copiasExternas().registrar(new ArquivoExterno(caminho, materiaId, hash, relogio.agora()));
            return null;
        });
    }

    private SituacaoDaCopia marcar(String materiaId, EstadoDaCopia estado, String detalhe) {
        SituacaoDaCopia s = new SituacaoDaCopia(materiaId, estado, detalhe, relogio.agora());
        uow.executar(r -> {
            r.copiasExternas().marcar(s);
            return null;
        });
        return s;
    }

    // ------------------------------------------------------------------ auxiliares

    private static Optional<Path> pasta(Repositorios r) {
        return r.configuracoes().ler(CHAVE_PASTA).map(Path::of);
    }

    private Usuario exigirGestor(Repositorios r, Sessao sessao) {
        Usuario u = acesso.operante(r, sessao);
        if (!u.papel().gestor()) {
            throw new AcessoNegado("somente administrador ou suporte pode escolher a pasta externa");
        }
        return u;
    }

    private Usuario exigirPastaConfigurada(Repositorios r, Sessao sessao) {
        Usuario u = acesso.exigir(r, sessao, Permissao.EXPORTAR);
        if (pasta(r).isEmpty()) {
            throw new ErroDeDominio("a pasta externa ainda não foi configurada");
        }
        return u;
    }

    private static String identificacao(Repositorios r, String materiaId) {
        return r.materias().buscar(materiaId).map(m -> m.vigente().identificacao()).orElse(materiaId);
    }

    /** Caminhos comparados sem distinguir maiúsculas, como no Windows e no banco. */
    private static String chave(String caminho) {
        return caminho.toLowerCase(java.util.Locale.ROOT);
    }

    private static String falha(RuntimeException e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
