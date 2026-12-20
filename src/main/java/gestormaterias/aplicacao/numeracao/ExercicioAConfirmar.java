package gestormaterias.aplicacao.numeracao;

import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import java.time.Instant;

/**
 * Primeiro protocolo do exercício: a data e a hora do computador precisam ser confirmadas antes
 * (ver {@link ConferenciaDoRelogio}). Nada foi reservado.
 */
public final class ExercicioAConfirmar extends ErroDeDominio {
    private static final long serialVersionUID = 1L;
    private final int exercicio;
    private final transient Instant agora;

    public ExercicioAConfirmar(CalendarioInstitucional calendario, Instant agora, int exercicio) {
        super("primeiro protocolo de " + exercicio + ": confirme que a data e a hora do computador estão certas ("
                + calendario.textoParaRegistro(agora) + ")");
        this.exercicio = exercicio;
        this.agora = agora;
    }

    public int exercicio() { return exercicio; }

    public Instant agora() { return agora; }
}
