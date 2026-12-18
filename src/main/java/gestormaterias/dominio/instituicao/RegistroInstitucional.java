package gestormaterias.dominio.instituicao;

import java.time.Instant;
import java.util.Objects;

/** Dados da Câmara como foram gravados numa alteração; nunca muda depois de gravado. */
public record RegistroInstitucional(long id, DadosInstitucionais dados, Instant vigenteDesde, String alteradoPor) {
    public RegistroInstitucional {
        Objects.requireNonNull(dados);
        Objects.requireNonNull(vigenteDesde);
    }
}
