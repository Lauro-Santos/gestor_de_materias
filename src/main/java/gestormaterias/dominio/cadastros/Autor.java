package gestormaterias.dominio.cadastros;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Autor de matérias, cadastrado manualmente por exercício (§3).
 *
 * <p>Só autores cadastrados podem ser associados a matérias; não há texto livre nem criação
 * automática. Um autor copiado de outro exercício guarda a referência ao registro de origem.
 */
public final class Autor {
    public static final int MAX_NOME = 200;

    private final String id;
    private final int exercicio;
    private String nome;
    private NaturezaAutor natureza;
    private boolean ativo;
    private final String copiadoDeId;
    private final Instant criadoEm;
    private Instant alteradoEm;

    private Autor(String id, int exercicio, String nome, NaturezaAutor natureza, boolean ativo,
            String copiadoDeId, Instant criadoEm, Instant alteradoEm) {
        if (exercicio < 1900 || exercicio > 9999) {
            throw new ErroDeDominio("exercício inválido: " + exercicio);
        }
        this.id = Objects.requireNonNull(id, "id");
        this.exercicio = exercicio;
        this.nome = Textos.exigir(nome, "nome do autor", MAX_NOME);
        this.natureza = Objects.requireNonNull(natureza, "natureza");
        this.ativo = ativo;
        this.copiadoDeId = copiadoDeId;
        this.criadoEm = Objects.requireNonNull(criadoEm, "criadoEm");
        this.alteradoEm = Objects.requireNonNull(alteradoEm, "alteradoEm");
    }

    public static Autor novo(int exercicio, String nome, NaturezaAutor natureza, Instant em) {
        return new Autor(UUID.randomUUID().toString(), exercicio, nome, natureza, true, null, em, em);
    }

    /** Novo registro no exercício de destino, com os dados deste autor. */
    public Autor copiarPara(int exercicioDestino, Instant em) {
        if (exercicioDestino == exercicio) {
            throw new ErroDeDominio("o exercício de destino deve ser diferente do de origem");
        }
        return new Autor(UUID.randomUUID().toString(), exercicioDestino, nome, natureza, true, id, em, em);
    }

    public static Autor reconstituir(String id, int exercicio, String nome, NaturezaAutor natureza,
            boolean ativo, String copiadoDeId, Instant criadoEm, Instant alteradoEm) {
        return new Autor(id, exercicio, nome, natureza, ativo, copiadoDeId, criadoEm, alteradoEm);
    }

    public void alterar(String nome, NaturezaAutor natureza, Instant em) {
        String n = Textos.exigir(nome, "nome do autor", MAX_NOME);
        this.natureza = Objects.requireNonNull(natureza, "natureza");
        this.nome = n;
        this.alteradoEm = em;
    }

    public void ativar(Instant em) {
        ativo = true;
        alteradoEm = em;
    }

    /** Autor inativo continua no histórico, mas não pode ser escolhido em novas matérias. */
    public void desativar(Instant em) {
        ativo = false;
        alteradoEm = em;
    }

    public String id() { return id; }
    public int exercicio() { return exercicio; }
    public String nome() { return nome; }
    public NaturezaAutor natureza() { return natureza; }
    public boolean ativo() { return ativo; }
    public Optional<String> copiadoDeId() { return Optional.ofNullable(copiadoDeId); }
    public Instant criadoEm() { return criadoEm; }
    public Instant alteradoEm() { return alteradoEm; }

    @Override
    public String toString() {
        return "Autor[" + nome + "/" + exercicio + ", " + natureza + (ativo ? "" : ", inativo") + "]";
    }
}
