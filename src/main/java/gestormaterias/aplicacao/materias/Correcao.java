package gestormaterias.aplicacao.materias;

import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Pedido de correção (§6). Campos {@code null} ficam como estão. O motivo é obrigatório.
 *
 * <p>Números: {@code numeroGeral} e {@code numeroMateria} pedem um número escolhido
 * manualmente (reutilização ou correção). Ao mudar o tipo sem informar {@code numeroMateria},
 * a matéria recebe o próximo número automático do novo tipo.
 *
 * <p>{@code semelhancasConfirmadas}: matérias com ementa semelhante à nova ementa que a pessoa
 * conferiu (§8); sem elas, a correção da ementa para no alerta ({@link
 * gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar}).
 */
public record Correcao(
        String motivo,
        String ementa,
        List<String> autorIds,
        String tipoId,
        Integer numeroGeral,
        Integer numeroMateria,
        Instant dataOficial,
        Path pdfOriginal,
        ConfiguracaoDoSelo selo,
        Set<String> semelhancasConfirmadas) {

    public Correcao {
        semelhancasConfirmadas = semelhancasConfirmadas == null ? Set.of() : Set.copyOf(semelhancasConfirmadas);
    }

    public static Builder motivo(String motivo) {
        return new Builder(motivo);
    }

    public static final class Builder {
        private final String motivo;
        private String ementa;
        private List<String> autorIds;
        private String tipoId;
        private Integer numeroGeral;
        private Integer numeroMateria;
        private Instant dataOficial;
        private Path pdfOriginal;
        private ConfiguracaoDoSelo selo;
        private Set<String> semelhancasConfirmadas;

        private Builder(String motivo) {
            this.motivo = motivo;
        }

        public Builder ementa(String v) { ementa = v; return this; }
        public Builder autores(List<String> v) { autorIds = v == null ? null : List.copyOf(v); return this; }
        public Builder tipo(String v) { tipoId = Objects.requireNonNull(v); return this; }
        public Builder numeroGeral(int v) { numeroGeral = v; return this; }
        public Builder numeroMateria(int v) { numeroMateria = v; return this; }
        public Builder dataOficial(Instant v) { dataOficial = Objects.requireNonNull(v); return this; }
        /** Arquivo que substitui o PDF original (o anterior continua guardado no histórico). */
        public Builder pdfOriginal(Path v) { pdfOriginal = Objects.requireNonNull(v); return this; }
        /** Novo modelo e posições do selo (campos "aparência" e "posição, escala ou rotação"). */
        public Builder selo(ConfiguracaoDoSelo v) { selo = Objects.requireNonNull(v); return this; }
        /** Ids das matérias semelhantes que a pessoa conferiu (§8). */
        public Builder semelhancasConfirmadas(Set<String> v) { semelhancasConfirmadas = Set.copyOf(v); return this; }

        public Correcao montar() {
            return new Correcao(motivo, ementa, autorIds, tipoId, numeroGeral, numeroMateria, dataOficial, pdfOriginal, selo,
                    semelhancasConfirmadas);
        }
    }
}
