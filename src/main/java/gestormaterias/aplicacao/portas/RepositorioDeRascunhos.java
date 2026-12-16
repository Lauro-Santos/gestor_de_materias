package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.rascunhos.Rascunho;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeRascunhos {
    Optional<Rascunho> buscar(String id);

    /** Rascunho aberto do usuário com este PDF (há no máximo um por usuário). */
    Optional<Rascunho> abertoComDocumento(String hash, String usuarioId);

    /** Rascunhos abertos do usuário, do mais recente para o mais antigo. */
    List<Rascunho> abertos(String usuarioId);

    void salvar(Rascunho rascunho);
}
