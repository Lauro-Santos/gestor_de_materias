package gestormaterias.dominio.acervo;

import gestormaterias.dominio.Textos;
import java.util.Optional;

/**
 * Situação de uma lei (§9). O sistema não deduz a vigência: vale o que a pessoa informou, e sem
 * informação a situação é {@link #DESCONHECIDA}.
 */
public enum SituacaoDaLei {
    VIGENTE("vigente"),
    REVOGADA("revogada"),
    PARCIALMENTE_REVOGADA("revogada em parte"),
    DESCONHECIDA("situação não informada");

    private final String descricao;

    SituacaoDaLei(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }

    /** Reconhece a situação escrita numa planilha; vazio vale {@link #DESCONHECIDA}. */
    public static Optional<SituacaoDaLei> reconhecer(String texto) {
        String k = Textos.chave(texto);
        if (k == null || k.isEmpty() || k.equals("desconhecida") || k.equals("nao informada")
                || k.equals(Textos.chave(DESCONHECIDA.descricao))) {
            return Optional.of(DESCONHECIDA);
        }
        return switch (k) {
            case "vigente", "em vigor" -> Optional.of(VIGENTE);
            case "revogada", "revogada totalmente", "revogada integralmente" -> Optional.of(REVOGADA);
            case "parcial", "parcialmente revogada", "revogada parcialmente", "revogada em parte" ->
                    Optional.of(PARCIALMENTE_REVOGADA);
            default -> Optional.empty();
        };
    }
}
