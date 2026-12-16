package gestormaterias.aplicacao.numeracao;

import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.RegistroInativo;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.Sequencia;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Casos de uso de numeração (documento mestre, §2 e §5).
 *
 * <p>O protocolo reserva os dois números numa transação, gera e valida os arquivos fora dela e
 * só então confirma, também numa transação. Reservas que sobrarem de uma falha são descartadas na
 * recuperação, sem consumir números confirmados.
 *
 * <p>Ainda não verifica permissões: isso entra com o módulo de identidade (§7).
 */
public final class ServicoDeNumeracao {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;

    public ServicoDeNumeracao(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
    }

    /**
     * Reserva o próximo protocolo geral e o próximo número do tipo, atomicamente. O tipo deve estar
     * ativo. O exercício é o ano corrente no fuso institucional: não há protocolo retroativo.
     */
    public ReservaDeNumeros reservar(String materiaId, String tipoId) {
        return uow.executar(r -> reservar(r, materiaId, tipoId));
    }

    /** Variante para compor com outras operações na mesma transação. */
    public ReservaDeNumeros reservar(UnidadeDeTrabalho.Repositorios r, String materiaId, String tipoId) {
        Instant agora = relogio.agora();
        int exercicio = calendario.exercicioDe(agora);
        TipoDeMateria tipo = r.tipos().buscar(tipoId)
                .orElseThrow(() -> new RegistroInexistente("tipo de matéria não encontrado"));
        if (!tipo.ativo()) {
            throw new RegistroInativo("o tipo \"" + tipo.nome() + "\" está inativo");
        }
        Escopo geral = Escopo.geral(exercicio);
        Escopo materia = Escopo.materia(exercicio, tipoId);
        Sequencia sg = r.sequencias().carregar(geral);
        Sequencia sm = r.sequencias().carregar(materia);
        Atribuicao ag = sg.reservarAutomatico(materiaId, agora);
        Atribuicao am = sm.reservarAutomatico(materiaId, agora);
        r.sequencias().salvar(sg);
        r.sequencias().salvar(sm);
        return new ReservaDeNumeros(materiaId, geral, ag.id(), ag.numero(), materia, am.id(), am.numero(), agora);
    }

    /** Torna vigentes os dois números reservados, atomicamente. */
    public void confirmar(ReservaDeNumeros reserva) {
        uow.executar(r -> {
            confirmar(r, reserva);
            return null;
        });
    }

    /** Variante para compor com outras operações na mesma transação. */
    public void confirmar(UnidadeDeTrabalho.Repositorios r, ReservaDeNumeros reserva) {
        Instant agora = relogio.agora();
        Sequencia sg = r.sequencias().carregar(reserva.escopoGeral());
        Sequencia sm = r.sequencias().carregar(reserva.escopoMateria());
        sg.confirmar(reserva.atribuicaoGeralId(), agora);
        sm.confirmar(reserva.atribuicaoMateriaId(), agora);
        r.sequencias().salvar(sg);
        r.sequencias().salvar(sm);
    }

    /** Descarta uma reserva que não chegou a ser confirmada (falha durante o protocolo). */
    public void descartar(ReservaDeNumeros reserva, String motivo) {
        uow.executar(r -> {
            Instant agora = relogio.agora();
            for (var par : List.of(
                    java.util.Map.entry(reserva.escopoGeral(), reserva.atribuicaoGeralId()),
                    java.util.Map.entry(reserva.escopoMateria(), reserva.atribuicaoMateriaId()))) {
                Sequencia s = r.sequencias().carregar(par.getKey());
                s.descartarReserva(par.getValue(), motivo, agora);
                r.sequencias().salvar(s);
            }
            return null;
        });
    }

    /** Descarta todas as reservas não consolidadas (recuperação ao iniciar). Devolve quantas. */
    public int descartarReservasPendentes(String motivo) {
        return uow.executar(r -> {
            Instant agora = relogio.agora();
            List<Atribuicao> pendentes = r.sequencias().reservasPendentes();
            for (Escopo escopo : pendentes.stream().map(Atribuicao::escopo).distinct().toList()) {
                Sequencia s = r.sequencias().carregar(escopo);
                pendentes.stream()
                        .filter(a -> a.escopo().equals(escopo))
                        .forEach(a -> s.descartarReserva(a.id(), motivo, agora));
                r.sequencias().salvar(s);
            }
            return pendentes.size();
        });
    }

    /** Situação atual de uma sequência (somente leitura). */
    public Sequencia consultar(Escopo escopo) {
        return uow.ler(r -> r.sequencias().carregar(escopo));
    }
}
