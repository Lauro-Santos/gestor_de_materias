package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Dados da Câmara, com histórico: cada alteração é um registro novo, que nunca muda. */
public interface RepositorioDeInstituicao {
    /** O registro mais recente, se a Câmara já foi configurada. */
    Optional<RegistroInstitucional> vigente();

    Optional<RegistroInstitucional> buscar(long id);

    /** Do mais recente ao mais antigo. */
    List<RegistroInstitucional> historico();

    RegistroInstitucional registrar(DadosInstitucionais dados, Instant em, String usuarioId);
}
