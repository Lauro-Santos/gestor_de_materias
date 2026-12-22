package gestormaterias.aplicacao.documentos;

import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.util.List;
import java.util.stream.Collectors;

/** Identifica o alerta conferido: original, posição/modelo, dimensões e páginas exatas. */
public record SobreposicaoDoSelo(String hash, ConfiguracaoDoSelo selo, double larguraMm, double alturaMm,
        List<Integer> paginas) {
    public SobreposicaoDoSelo {
        paginas = List.copyOf(paginas);
    }

    public String resumo() {
        return "páginas " + paginas.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
