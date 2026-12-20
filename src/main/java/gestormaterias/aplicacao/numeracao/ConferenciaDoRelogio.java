package gestormaterias.aplicacao.numeracao;

import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.numeracao.Escopo;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Conferência do relógio do computador antes dos atos oficiais (§2, APROVADO pelo usuário em
 * 2026-12-20): o protocolo usa a data e a hora do computador para o exercício e a data oficial.
 *
 * <ul>
 *   <li>Relógio que voltou no tempo: se a hora atual for anterior ao registro de data mais alta
 *       da auditoria (com {@link #TOLERANCIA} para pequenos acertos automáticos do relógio), o
 *       protocolo, a correção e o cancelamento são bloqueados. Se o relógio esteve adiantado e já
 *       foi acertado, um gestor reconhece o acerto (com senha e motivo, na auditoria) e os
 *       registros anteriores deixam de contar.
 *   <li>Primeiro protocolo do exercício: enquanto o exercício atual não tiver nenhum protocolo,
 *       alguém com permissão de protocolar precisa confirmar a data e a hora do computador (fica
 *       na auditoria). Vale também para o primeiro protocolo de uma instalação nova.
 * </ul>
 */
public final class ConferenciaDoRelogio {
    /** REFERÊNCIA: folga para acertos automáticos do relógio (sincronização pela internet). */
    public static final Duration TOLERANCIA = Duration.ofMinutes(5);
    /**
     * Configuração: ordem do último registro da auditoria antes do acerto do relógio reconhecido
     * por um gestor; registros até ela não contam na conferência.
     */
    public static final String CHAVE_ACERTO_DO_RELOGIO = "relogio_acertado_apos";
    /** Configuração: último exercício cuja data e hora foram confirmadas. */
    public static final String CHAVE_EXERCICIO_CONFIRMADO = "exercicio_confirmado";

    private ConferenciaDoRelogio() {}

    /** @throws RelogioAtrasado se a hora atual for anterior ao registro de data mais alta */
    public static void exigirRelogioCoerente(Repositorios r, Instant agora, CalendarioInstitucional calendario) {
        long apos = r.configuracoes().ler(CHAVE_ACERTO_DO_RELOGIO).map(Long::parseLong).orElse(0L);
        Optional<Instant> ultimo = r.auditoria().maiorData(apos);
        if (ultimo.isPresent() && agora.isBefore(ultimo.get().minus(TOLERANCIA))) {
            throw new RelogioAtrasado(calendario, agora, ultimo.get());
        }
    }

    /** Se o exercício atual ainda não tem protocolo e a sua data e hora não foram confirmadas. */
    public static boolean precisaConfirmar(Repositorios r, int exercicio) {
        if (r.sequencias().carregar(Escopo.geral(exercicio)).maiorAtribuido() > 0) {
            return false;
        }
        return !r.configuracoes().ler(CHAVE_EXERCICIO_CONFIRMADO).map(String.valueOf(exercicio)::equals).orElse(false);
    }

    /** @throws ExercicioAConfirmar se o primeiro protocolo do exercício ainda não foi confirmado */
    public static void exigirExercicioConfirmado(Repositorios r, Instant agora, CalendarioInstitucional calendario) {
        int exercicio = calendario.exercicioDe(agora);
        if (precisaConfirmar(r, exercicio)) {
            throw new ExercicioAConfirmar(calendario, agora, exercicio);
        }
    }
}
