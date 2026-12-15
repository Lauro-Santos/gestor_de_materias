package gestormaterias.dominio.numeracao;

public enum EstadoAtribuicao {
    RESERVADA,
    VIGENTE,
    /** Foi vigente e deixou de ser (cancelamento ou correção). */
    LIBERADA,
    /** Reserva abandonada antes da confirmação; nunca foi vigente. */
    DESCARTADA;

    public boolean ocupaNumero() {
        return this == RESERVADA || this == VIGENTE;
    }
}
