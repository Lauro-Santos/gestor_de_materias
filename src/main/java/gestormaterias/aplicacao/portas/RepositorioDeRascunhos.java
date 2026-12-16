package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.rascunhos.Rascunho;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeRascunhos {
    Optional<Rascunho> buscar(String id);

    /** Rascunho aberto com este PDF (há no máximo um). */
    Optional<Rascunho> abertoComDocumento(String hash);

    /** Rascunhos abertos, do mais recente para o mais antigo. */
    List<Rascunho> abertos();

    void salvar(Rascunho rascunho);
}
