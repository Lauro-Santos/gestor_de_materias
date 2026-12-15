package gestormaterias.dominio.numeracao;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Vínculo histórico entre um número e uma matéria.
 *
 * <p>O estado só é alterado pela {@link Sequencia} que contém a atribuição.
 */
public final class Atribuicao {
    private final String id;
    private final Escopo escopo;
    private final int numero;
    private final String materiaId;
    private final OrigemAtribuicao origem;
    private final String motivo;
    private final Instant reservadaEm;
    private EstadoAtribuicao estado;
    private Instant confirmadaEm;
    private Instant encerradaEm;
    private String motivoEncerramento;

    /** Construtor completo, usado também para reconstituir dados persistidos. */
    public Atribuicao(
            String id,
            Escopo escopo,
            int numero,
            String materiaId,
            OrigemAtribuicao origem,
            String motivo,
            EstadoAtribuicao estado,
            Instant reservadaEm,
            Instant confirmadaEm,
            Instant encerradaEm,
            String motivoEncerramento) {
        this.id = Objects.requireNonNull(id, "id");
        this.escopo = Objects.requireNonNull(escopo, "escopo");
        this.numero = numero;
        this.materiaId = Objects.requireNonNull(materiaId, "materiaId");
        this.origem = Objects.requireNonNull(origem, "origem");
        this.motivo = motivo;
        this.estado = Objects.requireNonNull(estado, "estado");
        this.reservadaEm = Objects.requireNonNull(reservadaEm, "reservadaEm");
        this.confirmadaEm = confirmadaEm;
        this.encerradaEm = encerradaEm;
        this.motivoEncerramento = motivoEncerramento;
    }

    void confirmar(Instant em) {
        estado = EstadoAtribuicao.VIGENTE;
        confirmadaEm = em;
    }

    void encerrar(EstadoAtribuicao novoEstado, Instant em, String motivo) {
        estado = novoEstado;
        encerradaEm = em;
        motivoEncerramento = motivo;
    }

    public String id() { return id; }
    public Escopo escopo() { return escopo; }
    public int numero() { return numero; }
    public String materiaId() { return materiaId; }
    public OrigemAtribuicao origem() { return origem; }
    public Optional<String> motivo() { return Optional.ofNullable(motivo); }
    public EstadoAtribuicao estado() { return estado; }
    public Instant reservadaEm() { return reservadaEm; }
    public Optional<Instant> confirmadaEm() { return Optional.ofNullable(confirmadaEm); }
    public Optional<Instant> encerradaEm() { return Optional.ofNullable(encerradaEm); }
    public Optional<String> motivoEncerramento() { return Optional.ofNullable(motivoEncerramento); }

    @Override
    public String toString() {
        return "Atribuicao[" + escopo + " nº " + numero + ", matéria " + materiaId + ", " + estado + "]";
    }
}
