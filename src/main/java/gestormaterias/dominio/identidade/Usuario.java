package gestormaterias.dominio.identidade;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Usuário do aplicativo (§7).
 *
 * <p>Não há exclusão: usuários são desativados, para que a auditoria continue apontando para
 * eles. O login não muda depois de criado (REFERÊNCIA), também para preservar a auditoria. A
 * senha é guardada só codificada (Argon2id); quem cria o usuário ou redefine sua senha informa
 * uma senha temporária, que o usuário precisa trocar no primeiro acesso.
 */
public final class Usuario {
    public static final int MAX_NOME = 200;
    public static final int MIN_LOGIN = 3;
    public static final int MAX_LOGIN = 40;
    private static final Pattern LOGIN = Pattern.compile("[\\p{L}\\p{N}._\\-]+");

    private final String id;
    private final String login;
    private String nome;
    private Papel papel;
    private Set<Permissao> permissoes;
    private boolean ativo;
    private String senhaCodificada;
    private boolean trocarSenha;
    private int tentativasErradas;
    private Instant bloqueadoAte;
    private final Instant criadoEm;
    private Instant alteradoEm;

    private Usuario(String id, String login, String nome, Papel papel, Set<Permissao> permissoes, boolean ativo,
            String senhaCodificada, boolean trocarSenha, int tentativasErradas, Instant bloqueadoAte,
            Instant criadoEm, Instant alteradoEm) {
        this.id = Objects.requireNonNull(id, "id");
        this.login = validarLogin(login);
        this.nome = Textos.exigir(nome, "nome do usuário", MAX_NOME);
        this.papel = Objects.requireNonNull(papel, "papel");
        this.permissoes = normalizar(papel, permissoes);
        this.ativo = ativo;
        this.senhaCodificada = Objects.requireNonNull(senhaCodificada, "senhaCodificada");
        this.trocarSenha = trocarSenha;
        if (tentativasErradas < 0) {
            throw new IllegalArgumentException("tentativas negativas");
        }
        this.tentativasErradas = tentativasErradas;
        this.bloqueadoAte = bloqueadoAte;
        this.criadoEm = Objects.requireNonNull(criadoEm, "criadoEm");
        this.alteradoEm = Objects.requireNonNull(alteradoEm, "alteradoEm");
    }

    public static Usuario novo(String login, String nome, Papel papel, Set<Permissao> permissoes,
            String senhaCodificada, boolean trocarSenha, Instant em) {
        return new Usuario(UUID.randomUUID().toString(), login, nome, papel, permissoes, true,
                senhaCodificada, trocarSenha, 0, null, em, em);
    }

    public static Usuario reconstituir(String id, String login, String nome, Papel papel, Set<Permissao> permissoes,
            boolean ativo, String senhaCodificada, boolean trocarSenha, int tentativasErradas, Instant bloqueadoAte,
            Instant criadoEm, Instant alteradoEm) {
        return new Usuario(id, login, nome, papel, permissoes, ativo, senhaCodificada, trocarSenha,
                tentativasErradas, bloqueadoAte, criadoEm, alteradoEm);
    }

    /** Usuário ativo com a permissão (gestores têm todas). */
    public boolean pode(Permissao permissao) {
        return ativo && (papel.gestor() || permissoes.contains(permissao));
    }

    public void alterar(String nome, Papel papel, Set<Permissao> permissoes, Instant em) {
        String n = Textos.exigir(nome, "nome do usuário", MAX_NOME);
        Papel p = Objects.requireNonNull(papel, "papel");
        this.permissoes = normalizar(p, permissoes);
        this.nome = n;
        this.papel = p;
        this.alteradoEm = em;
    }

    /** Nova senha (definida pelo usuário ou redefinida pelo administrador) também desbloqueia a conta. */
    public void definirSenha(String senhaCodificada, boolean trocarNoProximoAcesso, Instant em) {
        this.senhaCodificada = Objects.requireNonNull(senhaCodificada, "senhaCodificada");
        this.trocarSenha = trocarNoProximoAcesso;
        this.tentativasErradas = 0;
        this.bloqueadoAte = null;
        this.alteradoEm = em;
    }

    // ------------------------------------------------------------------ bloqueio por senha errada

    /** A conta de suporte nunca fica bloqueada (decisão do usuário, 2026-12-16). */
    public boolean bloqueado(Instant agora) {
        return papel != Papel.SUPORTE && bloqueadoAte != null && agora.isBefore(bloqueadoAte);
    }

    /** Lança {@link ContaBloqueada} se o bloqueio estiver em vigor. */
    public void exigirDesbloqueado(Instant agora) {
        if (bloqueado(agora)) {
            throw new ContaBloqueada(bloqueadoAte);
        }
    }

    /**
     * Conta uma senha errada. Um bloqueio já vencido é esquecido e a contagem recomeça.
     *
     * @return {@code true} se esta tentativa bloqueou a conta
     */
    public boolean registrarSenhaErrada(Instant agora) {
        if (bloqueadoAte != null && !agora.isBefore(bloqueadoAte)) {
            bloqueadoAte = null;
            tentativasErradas = 0;
        }
        tentativasErradas++;
        if (papel == Papel.SUPORTE) {
            return false; // conta, para aparecer na lista e na auditoria, mas nunca bloqueia
        }
        if (tentativasErradas >= PoliticaDeBloqueio.TENTATIVAS && bloqueadoAte == null) {
            bloqueadoAte = agora.plus(PoliticaDeBloqueio.DURACAO);
            return true;
        }
        return false;
    }

    /** Senha certa: zera a contagem. Devolve {@code true} se havia algo a zerar. */
    public boolean registrarSenhaCerta() {
        boolean mudou = tentativasErradas != 0 || bloqueadoAte != null;
        tentativasErradas = 0;
        bloqueadoAte = null;
        return mudou;
    }

    public void desbloquear(Instant em) {
        tentativasErradas = 0;
        bloqueadoAte = null;
        alteradoEm = em;
    }

    public void ativar(Instant em) {
        ativo = true;
        alteradoEm = em;
    }

    public void desativar(Instant em) {
        ativo = false;
        alteradoEm = em;
    }

    // ------------------------------------------------------------------ regras entre contas

    /** Só administrador e suporte gerenciam usuários. */
    public void exigirGestor() {
        if (!ativo || !papel.gestor()) {
            throw new AcessoNegado("somente administrador ou suporte pode gerenciar usuários");
        }
    }

    /** O usuário (gestor) pode alterar a conta {@code alvo}? A conta de suporte é protegida. */
    public void exigirPodeAlterar(Usuario alvo) {
        exigirGestor();
        if (alvo.papel == Papel.SUPORTE && papel != Papel.SUPORTE) {
            throw new AcessoNegado("a conta de suporte só pode ser alterada pelo suporte");
        }
    }

    /** Só o suporte cria contas de suporte ou dá esse papel a alguém. */
    public void exigirPodeAtribuir(Papel novo) {
        exigirGestor();
        if (novo == Papel.SUPORTE && papel != Papel.SUPORTE) {
            throw new AcessoNegado("somente o suporte pode criar ou atribuir o papel de suporte");
        }
    }

    // ------------------------------------------------------------------ leitura

    public String id() { return id; }
    public String login() { return login; }
    public String nome() { return nome; }
    public Papel papel() { return papel; }
    /** Permissões concedidas a um operador; vazio para gestores, que têm todas. */
    public Set<Permissao> permissoes() { return Collections.unmodifiableSet(permissoes); }
    public boolean ativo() { return ativo; }
    public String senhaCodificada() { return senhaCodificada; }
    public boolean trocarSenha() { return trocarSenha; }
    public int tentativasErradas() { return tentativasErradas; }
    /** Fim do último bloqueio (pode já ter passado). */
    public java.util.Optional<Instant> bloqueadoAte() { return java.util.Optional.ofNullable(bloqueadoAte); }
    public Instant criadoEm() { return criadoEm; }
    public Instant alteradoEm() { return alteradoEm; }

    private static Set<Permissao> normalizar(Papel papel, Set<Permissao> permissoes) {
        EnumSet<Permissao> s = EnumSet.noneOf(Permissao.class);
        if (papel == Papel.OPERADOR && permissoes != null) {
            s.addAll(permissoes);
        }
        return s;
    }

    private static String validarLogin(String login) {
        String l = Textos.exigir(login, "login", MAX_LOGIN);
        if (l.codePointCount(0, l.length()) < MIN_LOGIN || !LOGIN.matcher(l).matches()) {
            throw new ErroDeDominio("o login deve ter de " + MIN_LOGIN + " a " + MAX_LOGIN
                    + " caracteres, só letras, números, ponto, hífen ou sublinhado, sem espaços");
        }
        return l;
    }

    @Override
    public String toString() {
        return "Usuario[" + login + ", " + papel + (ativo ? "" : ", inativo") + "]";
    }
}
