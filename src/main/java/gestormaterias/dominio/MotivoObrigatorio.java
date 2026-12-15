package gestormaterias.dominio;

/** Operação exige justificativa. */
public final class MotivoObrigatorio extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public MotivoObrigatorio() {
        super("informe a justificativa");
    }

    /** Devolve o motivo sem espaços nas pontas ou lança a exceção se estiver vazio. */
    public static String exigir(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new MotivoObrigatorio();
        }
        return motivo.strip();
    }
}
