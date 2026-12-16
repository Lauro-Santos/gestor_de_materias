package gestormaterias.dominio.selo;

import java.util.List;
import java.util.Objects;

/**
 * Texto do selo: os campos essenciais (§4), protocolo geral e identificação da matéria, mais a
 * data e hora oficial. Instituição e demais campos opcionais entram com as configurações
 * institucionais.
 */
public record ConteudoDoSelo(String protocoloGeral, String identificacao, String dataHora) {
    public ConteudoDoSelo {
        Objects.requireNonNull(protocoloGeral);
        Objects.requireNonNull(identificacao);
        Objects.requireNonNull(dataHora);
    }

    /** Linhas na ordem em que aparecem, conforme o modelo. */
    public List<String> linhas(ModeloDeSelo modelo) {
        return switch (modelo) {
            case INSTITUCIONAL -> List.of("PROTOCOLO GERAL Nº " + protocoloGeral, identificacao, dataHora);
            case MINIMALISTA -> List.of("Protocolo " + protocoloGeral + "  ·  " + identificacao, dataHora);
            case COMPACTO_EM_LINHA -> List.of("Protocolo " + protocoloGeral + " · " + identificacao + " · " + dataHora);
        };
    }
}
