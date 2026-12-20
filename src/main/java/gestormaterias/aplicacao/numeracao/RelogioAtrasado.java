package gestormaterias.aplicacao.numeracao;

import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import java.time.Instant;

/** O relógio do computador está antes de um registro já gravado: voltou no tempo, ou esteve adiantado. */
public final class RelogioAtrasado extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    public RelogioAtrasado(CalendarioInstitucional calendario, Instant agora, Instant ultimo) {
        super("o relógio do computador marca " + calendario.textoParaRegistro(agora)
                + ", antes de um registro já gravado (" + calendario.textoParaRegistro(ultimo)
                + "); confira a data e a hora do computador. Se o relógio esteve adiantado e agora está certo, "
                + "o administrador ou o suporte pode registrar o acerto do relógio");
    }
}
