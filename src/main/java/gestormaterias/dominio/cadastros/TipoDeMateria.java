package gestormaterias.dominio.cadastros;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Tipo de matéria legislativa, definido pelo usuário conforme o regimento interno (§3).
 *
 * <p>Tipos são permanentes (não dependem do exercício) e cada um tem sequência anual própria.
 * O identificador interno é imutável; nome e sigla podem mudar, e as matérias guardam o nome
 * vigente na época (snapshot) para preservar o histórico.
 */
public final class TipoDeMateria {
    public static final int MAX_NOME = 120;
    public static final int MAX_SIGLA = 12;
    public static final int MAX_DESCRICAO = 500;
    private static final Pattern SIGLA = Pattern.compile("[\\p{L}\\p{N}.\\-]+");

    private final String id;
    private String nome;
    private String sigla;
    private String descricao;
    private boolean ativo;
    private final Instant criadoEm;
    private Instant alteradoEm;

    private TipoDeMateria(String id, String nome, String sigla, String descricao, boolean ativo,
            Instant criadoEm, Instant alteradoEm) {
        this.id = Objects.requireNonNull(id, "id");
        this.nome = Textos.exigir(nome, "nome do tipo", MAX_NOME);
        this.sigla = validarSigla(sigla);
        this.descricao = Textos.opcional(descricao, "descrição", MAX_DESCRICAO);
        this.ativo = ativo;
        this.criadoEm = Objects.requireNonNull(criadoEm, "criadoEm");
        this.alteradoEm = Objects.requireNonNull(alteradoEm, "alteradoEm");
    }

    public static TipoDeMateria novo(String nome, String sigla, String descricao, Instant em) {
        return new TipoDeMateria(UUID.randomUUID().toString(), nome, sigla, descricao, true, em, em);
    }

    public static TipoDeMateria reconstituir(String id, String nome, String sigla, String descricao,
            boolean ativo, Instant criadoEm, Instant alteradoEm) {
        return new TipoDeMateria(id, nome, sigla, descricao, ativo, criadoEm, alteradoEm);
    }

    public void alterar(String nome, String sigla, String descricao, Instant em) {
        String n = Textos.exigir(nome, "nome do tipo", MAX_NOME);
        String s = validarSigla(sigla);
        String d = Textos.opcional(descricao, "descrição", MAX_DESCRICAO);
        this.nome = n;
        this.sigla = s;
        this.descricao = d;
        this.alteradoEm = em;
    }

    public void ativar(Instant em) {
        ativo = true;
        alteradoEm = em;
    }

    /** Tipo inativo continua no histórico, mas não pode receber novos protocolos. */
    public void desativar(Instant em) {
        ativo = false;
        alteradoEm = em;
    }

    private static String validarSigla(String sigla) {
        String s = Textos.opcional(sigla, "sigla", MAX_SIGLA);
        if (s != null && !SIGLA.matcher(s).matches()) {
            throw new ErroDeDominio("sigla deve conter só letras, números, ponto ou hífen, sem espaços");
        }
        return s;
    }

    public String id() { return id; }
    public String nome() { return nome; }
    public Optional<String> sigla() { return Optional.ofNullable(sigla); }
    public Optional<String> descricao() { return Optional.ofNullable(descricao); }
    public boolean ativo() { return ativo; }
    public Instant criadoEm() { return criadoEm; }
    public Instant alteradoEm() { return alteradoEm; }

    @Override
    public String toString() {
        return "TipoDeMateria[" + nome + (sigla == null ? "" : " (" + sigla + ")") + (ativo ? "" : ", inativo") + "]";
    }
}
