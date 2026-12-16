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
    private final Instant criadoEm;
    private Instant alteradoEm;

    private Usuario(String id, String login, String nome, Papel papel, Set<Permissao> permissoes, boolean ativo,
            String senhaCodificada, boolean trocarSenha, Instant criadoEm, Instant alteradoEm) {
        this.id = Objects.requireNonNull(id, "id");
        this.login = validarLogin(login);
        this.nome = Textos.exigir(nome, "nome do usuário", MAX_NOME);
        this.papel = Objects.requireNonNull(papel, "papel");
        this.permissoes = normalizar(papel, permissoes);
        this.ativo = ativo;
        this.senhaCodificada = Objects.requireNonNull(senhaCodificada, "senhaCodificada");
        this.trocarSenha = trocarSenha;
        this.criadoEm = Objects.requireNonNull(criadoEm, "criadoEm");
        this.alteradoEm = Objects.requireNonNull(alteradoEm, "alteradoEm");
    }

    public static Usuario novo(String login, String nome, Papel papel, Set<Permissao> permissoes,
            String senhaCodificada, boolean trocarSenha, Instant em) {
        return new Usuario(UUID.randomUUID().toString(), login, nome, papel, permissoes, true,
                senhaCodificada, trocarSenha, em, em);
    }

    public static Usuario reconstituir(String id, String login, String nome, Papel papel, Set<Permissao> permissoes,
            boolean ativo, String senhaCodificada, boolean trocarSenha, Instant criadoEm, Instant alteradoEm) {
        return new Usuario(id, login, nome, papel, permissoes, ativo, senhaCodificada, trocarSenha,
                criadoEm, alteradoEm);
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

    public void definirSenha(String senhaCodificada, boolean trocarNoProximoAcesso, Instant em) {
        this.senhaCodificada = Objects.requireNonNull(senhaCodificada, "senhaCodificada");
        this.trocarSenha = trocarNoProximoAcesso;
        this.alteradoEm = em;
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
