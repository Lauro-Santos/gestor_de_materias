package gestormaterias.dominio.materias;

import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.MotivoObrigatorio;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Matéria protocolada (§6). Agregado com identificador interno imutável, independente da
 * numeração pública, e a lista completa de versões.
 */
public final class Materia {
    private final String id;
    private EstadoMateria estado;
    private final List<VersaoDaMateria> versoes;
    private final Instant criadaEm;
    private Instant canceladaEm;
    private String motivoCancelamento;

    private Materia(String id, EstadoMateria estado, Collection<VersaoDaMateria> versoes, Instant criadaEm,
            Instant canceladaEm, String motivoCancelamento) {
        this.id = Objects.requireNonNull(id, "id");
        this.estado = Objects.requireNonNull(estado, "estado");
        this.versoes = new ArrayList<>(versoes);
        this.criadaEm = Objects.requireNonNull(criadaEm, "criadaEm");
        this.canceladaEm = canceladaEm;
        this.motivoCancelamento = motivoCancelamento;
        if (this.versoes.isEmpty()) {
            throw new IllegalArgumentException("matéria sem versões");
        }
        for (int i = 0; i < this.versoes.size(); i++) {
            if (this.versoes.get(i).versao() != i + 1) {
                throw new IllegalArgumentException("versões fora de sequência na matéria " + id);
            }
        }
        if ((estado == EstadoMateria.CANCELADA) != (canceladaEm != null && motivoCancelamento != null)) {
            throw new IllegalArgumentException("dados de cancelamento inconsistentes na matéria " + id);
        }
    }

    /** Cria a matéria no momento do protocolo, com a versão 1. */
    public static Materia protocolar(String id, VersaoDaMateria primeira) {
        if (primeira.versao() != 1) {
            throw new IllegalArgumentException("o protocolo cria a versão 1");
        }
        return new Materia(id, EstadoMateria.PROTOCOLADA, List.of(primeira), primeira.criadaEm(), null, null);
    }

    public static Materia reconstituir(String id, EstadoMateria estado, Collection<VersaoDaMateria> versoes,
            Instant criadaEm, Instant canceladaEm, String motivoCancelamento) {
        return new Materia(id, estado, versoes, criadaEm, canceladaEm, motivoCancelamento);
    }

    /**
     * Registra uma correção como nova versão.
     *
     * <p>REFERÊNCIA (pendência do §2): a correção não muda o exercício; a data oficial corrigida
     * deve continuar no mesmo ano.
     */
    public VersaoDaMateria corrigir(VersaoDaMateria nova, CalendarioInstitucional calendario) {
        exigirProtocolada();
        VersaoDaMateria atual = vigente();
        if (nova.versao() != atual.versao() + 1) {
            throw new IllegalArgumentException("a nova versão deve ser " + (atual.versao() + 1));
        }
        if (nova.exercicio() != atual.exercicio()
                || calendario.exercicioDe(nova.dataOficial()) != atual.exercicio()) {
            throw new ErroDeDominio("a correção não pode mudar o exercício da matéria (" + atual.exercicio() + ")");
        }
        Set<CampoCorrigivel> reais = VersaoDaMateria.diferencas(atual, nova);
        if (reais.isEmpty()) {
            throw new ErroDeDominio("a correção não altera nenhum campo");
        }
        if (!reais.equals(nova.camposAlterados())) {
            throw new IllegalArgumentException("campos alterados informados " + nova.camposAlterados()
                    + " diferem dos reais " + reais);
        }
        versoes.add(nova);
        return nova;
    }

    /** Cancelamento definitivo (§6). A liberação dos números é feita pelo serviço, na mesma transação. */
    public void cancelar(String motivo, Instant em) {
        exigirProtocolada();
        this.motivoCancelamento = MotivoObrigatorio.exigir(motivo);
        this.canceladaEm = Objects.requireNonNull(em, "em");
        this.estado = EstadoMateria.CANCELADA;
    }

    /** Correção e cancelamento só valem para matéria protocolada (cancelamento é definitivo). */
    public void exigirProtocolada() {
        if (estado != EstadoMateria.PROTOCOLADA) {
            throw new ErroDeDominio("a matéria está cancelada; cancelamento é definitivo");
        }
    }

    public String id() { return id; }
    public EstadoMateria estado() { return estado; }
    public List<VersaoDaMateria> versoes() { return List.copyOf(versoes); }
    public VersaoDaMateria vigente() { return versoes.getLast(); }
    public Instant criadaEm() { return criadaEm; }
    public Optional<Instant> canceladaEm() { return Optional.ofNullable(canceladaEm); }
    public Optional<String> motivoCancelamento() { return Optional.ofNullable(motivoCancelamento); }

    @Override
    public String toString() {
        VersaoDaMateria v = vigente();
        return "Materia[" + v.identificacao() + ", protocolo " + v.protocoloGeral() + ", " + estado + ", v" + v.versao() + "]";
    }
}
