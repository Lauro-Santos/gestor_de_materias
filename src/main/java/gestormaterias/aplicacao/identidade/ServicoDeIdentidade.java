package gestormaterias.aplicacao.identidade;

import static gestormaterias.aplicacao.auditoria.Auditor.campos;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.portas.CodificadorDeSenhas;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao;
import gestormaterias.dominio.identidade.ContaBloqueada;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.PoliticaDeSenha;
import gestormaterias.dominio.identidade.SenhaIncorreta;
import gestormaterias.dominio.identidade.Usuario;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Usuários, entrada no sistema e senhas (§7, RF077–091).
 *
 * <p>REFERÊNCIA adotada: a configuração inicial cria a conta de suporte e o primeiro
 * administrador; o administrador cria os demais usuários com senha temporária; ao menos um
 * administrador ativo deve existir sempre. Recuperação de acesso quando todos esquecem a senha
 * continua PENDENTE (§7).
 */
public final class ServicoDeIdentidade {
    private static final int MAX_LOGIN_REGISTRADO = 60;

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CodificadorDeSenhas senhas;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;
    private volatile String senhaFicticia;

    public ServicoDeIdentidade(UnidadeDeTrabalho uow, Relogio relogio, CodificadorDeSenhas senhas,
            ControleDeAcesso acesso) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.senhas = Objects.requireNonNull(senhas);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
    }

    // ------------------------------------------------------------------ configuração inicial

    /** Banco sem nenhum usuário: é preciso criar as contas iniciais antes de qualquer outra coisa. */
    public boolean precisaConfiguracaoInicial() {
        return uow.ler(r -> !r.usuarios().existeAlgum());
    }

    /** Cria a conta de suporte e a do primeiro administrador. Só funciona com o banco sem usuários. */
    public void configurarPrimeiroAcesso(NovaConta suporte, NovaConta administrador) {
        Objects.requireNonNull(suporte, "suporte");
        Objects.requireNonNull(administrador, "administrador");
        PoliticaDeSenha.validar(suporte.senha(), suporte.login());
        PoliticaDeSenha.validar(administrador.senha(), administrador.login());
        String hs = senhas.codificar(suporte.senha());
        String ha = senhas.codificar(administrador.senha());
        uow.executar(r -> {
            if (r.usuarios().existeAlgum()) {
                throw new ErroDeDominio("a configuração inicial já foi feita");
            }
            Instant agora = relogio.agora();
            Usuario s = Usuario.novo(suporte.login(), suporte.nome(), Papel.SUPORTE, Set.of(), hs, false, agora);
            Usuario a = Usuario.novo(administrador.login(), administrador.nome(), Papel.ADMINISTRADOR, Set.of(),
                    ha, false, agora);
            if (Textos.chave(s.login()).equals(Textos.chave(a.login()))) {
                throw new RegistroDuplicado("as duas contas precisam de logins diferentes");
            }
            r.usuarios().salvar(s);
            r.usuarios().salvar(a);
            auditor.registrar(r, null, AcaoAuditada.CONFIGURACAO_INICIAL, ObjetoAuditado.SISTEMA, null, null,
                    campos("suporte", s.login(), "administrador", a.login()), null);
            auditor.registrar(r, null, AcaoAuditada.USUARIO_CRIADO, ObjetoAuditado.USUARIO, s.id(), null,
                    descrever(s), null);
            auditor.registrar(r, null, AcaoAuditada.USUARIO_CRIADO, ObjetoAuditado.USUARIO, a.id(), null,
                    descrever(a), null);
            return null;
        });
    }

    // ------------------------------------------------------------------ entrada e senha própria

    /**
     * Entrada no sistema. A mensagem de erro é a mesma para login inexistente e senha errada, e
     * o tempo de resposta também (a senha é conferida mesmo sem usuário), para não revelar quais
     * logins existem. Tentativas recusadas ficam na auditoria.
     */
    public Sessao entrar(String login, String senha) {
        Optional<Usuario> encontrado = uow.ler(r -> r.usuarios().porLogin(login == null ? "" : login));
        if (encontrado.isEmpty()) {
            senhas.confere(senha == null ? "" : senha, senhaFicticia());
            registrarRecusa(null, login);
            throw new SenhaIncorreta("usuário ou senha incorretos");
        }
        Usuario u = acesso.conferirSenha(encontrado.get().id(), senha, AcaoAuditada.ENTRADA_RECUSADA,
                campos("login informado", loginRegistrado(login)), "usuário ou senha incorretos");
        if (!u.ativo()) {
            registrarRecusa(u, login);
            throw new AcessoNegado("esta conta está desativada; procure o administrador");
        }
        uow.executar(r -> {
            auditor.registrar(r, u, AcaoAuditada.ENTRADA, ObjetoAuditado.USUARIO, u.id(), null, null, null);
            return null;
        });
        return sessao(u);
    }

    /** O próprio usuário troca a senha, informando a atual. Encerra a exigência de senha temporária. */
    public Sessao trocarMinhaSenha(Sessao sessao, String senhaAtual, String novaSenha) {
        acesso.confirmarSenha(sessao, senhaAtual);
        PoliticaDeSenha.validar(novaSenha, sessao.login());
        if (novaSenha.equals(senhaAtual)) {
            throw new ErroDeDominio("a nova senha deve ser diferente da atual");
        }
        String codificada = senhas.codificar(novaSenha);
        return uow.executar(r -> {
            Usuario u = acesso.ativo(r, sessao);
            u.definirSenha(codificada, false, relogio.agora());
            r.usuarios().salvar(u);
            auditor.registrar(r, u, AcaoAuditada.SENHA_ALTERADA, ObjetoAuditado.USUARIO, u.id(), null, null, null);
            return sessao(u);
        });
    }

    /**
     * O usuário pode fazer a operação agora? Para a interface avisar antes de pedir dados; o caso
     * de uso confere de novo ao executar.
     */
    public boolean pode(Sessao sessao, Permissao permissao) {
        return uow.ler(r -> {
            try {
                acesso.exigir(r, sessao, permissao);
                return true;
            } catch (AcessoNegado e) {
                return false;
            }
        });
    }

    // ------------------------------------------------------------------ gestão de usuários

    public List<Usuario> listar(Sessao sessao) {
        return uow.ler(r -> {
            acesso.exigirGestor(r, sessao);
            return r.usuarios().listar();
        });
    }

    /** Cria um usuário com senha temporária, que ele precisará trocar no primeiro acesso. */
    public Usuario criar(Sessao sessao, String login, String nome, Papel papel, Set<Permissao> permissoes,
            String senhaTemporaria) {
        PoliticaDeSenha.validar(senhaTemporaria, login);
        String codificada = senhas.codificar(senhaTemporaria);
        return uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            ator.exigirPodeAtribuir(papel);
            Usuario novo = Usuario.novo(login, nome, papel, permissoes, codificada, true, relogio.agora());
            r.usuarios().porLogin(novo.login()).ifPresent(outro -> {
                throw new RegistroDuplicado("o login \"" + outro.login() + "\" já está em uso");
            });
            r.usuarios().salvar(novo);
            auditor.registrar(r, ator, AcaoAuditada.USUARIO_CRIADO, ObjetoAuditado.USUARIO, novo.id(), null,
                    descrever(novo), null);
            return novo;
        });
    }

    /** Altera nome, papel e permissões. O login não muda. */
    public Usuario alterar(Sessao sessao, String usuarioId, String nome, Papel papel, Set<Permissao> permissoes) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            Usuario alvo = obter(r, usuarioId);
            ator.exigirPodeAlterar(alvo);
            ator.exigirPodeAtribuir(papel);
            if (ator.id().equals(alvo.id()) && papel != alvo.papel()) {
                throw new AcessoNegado("não é possível mudar o próprio papel");
            }
            Map<String, String> antes = descrever(alvo);
            if (alvo.ativo() && alvo.papel() == Papel.ADMINISTRADOR && papel != Papel.ADMINISTRADOR) {
                exigirOutroAdministrador(r);
            }
            alvo.alterar(nome, papel, permissoes, relogio.agora());
            r.usuarios().salvar(alvo);
            Map<String, String> depois = descrever(alvo);
            auditor.registrar(r, ator, AcaoAuditada.USUARIO_ALTERADO, ObjetoAuditado.USUARIO, alvo.id(),
                    somenteDiferentes(antes, depois), somenteDiferentes(depois, antes), null);
            return alvo;
        });
    }

    public Usuario ativar(Sessao sessao, String usuarioId, boolean ativo) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            Usuario alvo = obter(r, usuarioId);
            ator.exigirPodeAlterar(alvo);
            if (alvo.ativo() == ativo) {
                return alvo;
            }
            if (ativo) {
                alvo.ativar(relogio.agora());
            } else {
                if (ator.id().equals(alvo.id())) {
                    throw new AcessoNegado("não é possível desativar a própria conta");
                }
                if (alvo.papel() == Papel.ADMINISTRADOR) {
                    exigirOutroAdministrador(r);
                }
                alvo.desativar(relogio.agora());
            }
            r.usuarios().salvar(alvo);
            auditor.registrar(r, ator, ativo ? AcaoAuditada.USUARIO_ATIVADO : AcaoAuditada.USUARIO_DESATIVADO,
                    ObjetoAuditado.USUARIO, alvo.id(), null, campos("login", alvo.login()), null);
            return alvo;
        });
    }

    /**
     * Redefine a senha de outro usuário (RF085) para uma senha temporária. Operação sensível:
     * exige a senha de quem está redefinindo.
     */
    public void redefinirSenha(Sessao sessao, String senhaDoResponsavel, String usuarioId, String senhaTemporaria) {
        acesso.confirmarSenha(sessao, senhaDoResponsavel);
        Usuario alvo0 = uow.ler(r -> obter(r, usuarioId));
        PoliticaDeSenha.validar(senhaTemporaria, alvo0.login());
        String codificada = senhas.codificar(senhaTemporaria);
        uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            Usuario alvo = obter(r, usuarioId);
            if (ator.id().equals(alvo.id())) {
                throw new ErroDeDominio("para a própria conta, use \"trocar minha senha\"");
            }
            ator.exigirPodeAlterar(alvo);
            alvo.definirSenha(codificada, true, relogio.agora());
            r.usuarios().salvar(alvo);
            auditor.registrar(r, ator, AcaoAuditada.SENHA_REDEFINIDA, ObjetoAuditado.USUARIO, alvo.id(), null,
                    campos("login", alvo.login()), null);
            return null;
        });
    }

    /** Desbloqueia antes do prazo uma conta bloqueada por senhas erradas. */
    public Usuario desbloquear(Sessao sessao, String usuarioId) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            Usuario alvo = obter(r, usuarioId);
            ator.exigirPodeAlterar(alvo);
            if (!alvo.bloqueado(relogio.agora()) && alvo.tentativasErradas() == 0) {
                return alvo;
            }
            alvo.desbloquear(relogio.agora());
            r.usuarios().salvar(alvo);
            auditor.registrar(r, ator, AcaoAuditada.CONTA_DESBLOQUEADA, ObjetoAuditado.USUARIO, alvo.id(), null,
                    campos("login", alvo.login()), null);
            return alvo;
        });
    }

    // ------------------------------------------------------------------ recuperação de acesso (§7)

    private static final java.security.SecureRandom ALEATORIO = new java.security.SecureRandom();

    /**
     * Gera o código de recuperação (APROVADO em 2026-12-21) e o devolve: é a única vez que ele
     * aparece. O código anterior do mesmo tipo deixa de valer. O do suporte só o suporte gera;
     * o da Câmara, o administrador ou o suporte. Exige a senha de quem gera.
     */
    public String gerarCodigoDeRecuperacao(Sessao sessao, String senha, CodigoDeRecuperacao.Tipo tipo) {
        Objects.requireNonNull(tipo, "tipo");
        uow.ler(r -> exigirPodeGerar(r, sessao, tipo));
        acesso.confirmarSenha(sessao, senha);
        String codigo = CodigoDeRecuperacao.gerar(ALEATORIO);
        String resumo = senhas.codificar(CodigoDeRecuperacao.normalizar(codigo).orElseThrow());
        uow.executar(r -> {
            Usuario ator = exigirPodeGerar(r, sessao, tipo);
            boolean substitui = r.recuperacao().buscar(tipo).map(CodigoDeRecuperacao.Estado::vigente).orElse(false);
            r.recuperacao().salvar(CodigoDeRecuperacao.Estado.gerado(tipo, resumo, relogio.agora(), ator.id()));
            auditor.registrar(r, ator, AcaoAuditada.CODIGO_DE_RECUPERACAO_GERADO, ObjetoAuditado.SISTEMA,
                    "codigo_de_recuperacao_" + tipo.name().toLowerCase(java.util.Locale.ROOT), null,
                    campos("código", tipo.descricao(), "substitui o anterior", substitui ? "sim" : "não"), null);
            return null;
        });
        return codigo;
    }

    private Usuario exigirPodeGerar(Repositorios r, Sessao sessao, CodigoDeRecuperacao.Tipo tipo) {
        Usuario ator = acesso.exigirGestor(r, sessao);
        if (tipo == CodigoDeRecuperacao.Tipo.SUPORTE && ator.papel() != Papel.SUPORTE) {
            throw new AcessoNegado("só o suporte gera o código de recuperação do suporte");
        }
        return ator;
    }

    /** Códigos que esta pessoa deveria ter guardado e que não valem (nunca gerados ou já usados). */
    public List<CodigoDeRecuperacao.Tipo> codigosDeRecuperacaoAusentes(Sessao sessao) {
        return uow.ler(r -> {
            Usuario u = acesso.exigirGestor(r, sessao);
            return java.util.Arrays.stream(CodigoDeRecuperacao.Tipo.values())
                    .filter(t -> t == CodigoDeRecuperacao.Tipo.CAMARA || u.papel() == Papel.SUPORTE)
                    .filter(t -> r.recuperacao().buscar(t).map(e -> !e.vigente()).orElse(true))
                    .toList();
        });
    }

    /**
     * Define uma senha nova para a conta indicada usando o código de recuperação, sem entrar no
     * sistema. O código do suporte vale para conta de suporte; o da Câmara, para administrador. A
     * conta precisa estar ativa. A senha nova é definitiva, a conta é desbloqueada e o código deixa
     * de valer (é preciso gerar outro). Código errado conta como senha errada: cinco seguidos
     * bloqueiam a recuperação daquele tipo por 15 minutos. Tudo fica na auditoria.
     */
    public void recuperarAcesso(CodigoDeRecuperacao.Tipo tipo, String codigoDigitado, String login, String novaSenha) {
        Objects.requireNonNull(tipo, "tipo");
        Instant agora0 = relogio.agora();
        CodigoDeRecuperacao.Estado estado = uow.ler(r -> r.recuperacao().buscar(tipo))
                .filter(CodigoDeRecuperacao.Estado::vigente)
                .orElseThrow(() -> {
                    recusarRecuperacao(tipo, login, "não há código vigente");
                    return new ErroDeDominio("não há código de recuperação " + tipo.descricao()
                            + " vigente (nunca foi gerado ou já foi usado)");
                });
        if (estado.bloqueado(agora0)) {
            throw new ContaBloqueada(estado.bloqueadoAte());
        }
        Optional<String> codigo = CodigoDeRecuperacao.normalizar(codigoDigitado);
        if (codigo.isEmpty() || !senhas.confere(codigo.get(), estado.resumo())) {
            uow.executar(r -> {
                CodigoDeRecuperacao.Estado atual = r.recuperacao().buscar(tipo).orElseThrow();
                r.recuperacao().salvar(atual.comTentativaErrada(relogio.agora()));
                auditor.registrar(r, null, AcaoAuditada.RECUPERACAO_RECUSADA, ObjetoAuditado.SISTEMA,
                        "codigo_de_recuperacao_" + tipo.name().toLowerCase(java.util.Locale.ROOT), null,
                        campos("código", tipo.descricao(), "login informado", loginRegistrado(login),
                                "motivo", "código incorreto"), null);
                return null;
            });
            throw new SenhaIncorreta("código de recuperação incorreto");
        }
        Usuario alvo0 = uow.ler(r -> r.usuarios().porLogin(login == null ? "" : login))
                .filter(u -> u.papel() == tipo.papel())
                .orElseThrow(() -> new ErroDeDominio("o login informado não é de uma conta de "
                        + tipo.papel().descricao().toLowerCase(java.util.Locale.ROOT)));
        if (!alvo0.ativo()) {
            throw new AcessoNegado("a conta \"" + alvo0.login() + "\" está desativada");
        }
        PoliticaDeSenha.validar(novaSenha, alvo0.login());
        String codificada = senhas.codificar(novaSenha);
        uow.executar(r -> {
            CodigoDeRecuperacao.Estado atual = r.recuperacao().buscar(tipo).orElseThrow();
            if (!estado.resumo().equals(atual.resumo())) {
                throw new ErroDeDominio("o código de recuperação mudou enquanto isso; tente de novo");
            }
            Usuario alvo = obter(r, alvo0.id());
            Instant agora = relogio.agora();
            alvo.definirSenha(codificada, false, agora);
            alvo.desbloquear(agora);
            r.usuarios().salvar(alvo);
            r.recuperacao().salvar(atual.usado());
            auditor.registrar(r, alvo, AcaoAuditada.ACESSO_RECUPERADO, ObjetoAuditado.USUARIO, alvo.id(), null,
                    campos("código", tipo.descricao(), "login", alvo.login()), null);
            return null;
        });
    }

    private void recusarRecuperacao(CodigoDeRecuperacao.Tipo tipo, String login, String motivo) {
        uow.executar(r -> {
            auditor.registrar(r, null, AcaoAuditada.RECUPERACAO_RECUSADA, ObjetoAuditado.SISTEMA,
                    "codigo_de_recuperacao_" + tipo.name().toLowerCase(java.util.Locale.ROOT), null,
                    campos("código", tipo.descricao(), "login informado", loginRegistrado(login), "motivo", motivo),
                    null);
            return null;
        });
    }

    // ------------------------------------------------------------------ auxiliares

    private static Sessao sessao(Usuario u) {
        return new Sessao(u.id(), u.login(), u.nome(), u.papel(), u.trocarSenha());
    }

    private static String loginRegistrado(String loginInformado) {
        String l = loginInformado == null ? "" : Textos.limpar(loginInformado);
        return l.length() > MAX_LOGIN_REGISTRADO ? l.substring(0, MAX_LOGIN_REGISTRADO) : l;
    }

    private void registrarRecusa(Usuario u, String loginInformado) {
        String registrado = loginRegistrado(loginInformado);
        uow.executar(r -> {
            auditor.registrar(r, u, AcaoAuditada.ENTRADA_RECUSADA, ObjetoAuditado.USUARIO, u == null ? null : u.id(),
                    null, campos("login informado", registrado), null);
            return null;
        });
    }

    private String senhaFicticia() {
        String s = senhaFicticia;
        if (s == null) {
            s = senhas.codificar("conta-inexistente-" + System.nanoTime());
            senhaFicticia = s;
        }
        return s;
    }

    private static Usuario obter(Repositorios r, String id) {
        return r.usuarios().buscar(id).orElseThrow(() -> new RegistroInexistente("usuário não encontrado"));
    }

    /** Chamado antes de um administrador ativo deixar de sê-lo: precisa sobrar outro. */
    private static void exigirOutroAdministrador(Repositorios r) {
        if (r.usuarios().administradoresAtivos() <= 1) {
            throw new AcessoNegado("é preciso manter ao menos um administrador ativo");
        }
    }

    static Map<String, String> descrever(Usuario u) {
        return campos("login", u.login(), "nome", u.nome(), "papel", u.papel().descricao(),
                "permissões", u.papel().gestor() ? "todas" : u.permissoes().stream()
                        .map(Permissao::name).collect(Collectors.toCollection(TreeSet::new)).toString());
    }

    private static Map<String, String> somenteDiferentes(Map<String, String> a, Map<String, String> b) {
        Map<String, String> m = new LinkedHashMap<>();
        a.forEach((k, v) -> {
            if (!Objects.equals(v, b.get(k))) {
                m.put(k, v);
            }
        });
        return m;
    }
}
