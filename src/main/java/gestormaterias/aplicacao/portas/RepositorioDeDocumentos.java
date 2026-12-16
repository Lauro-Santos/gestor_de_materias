package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.documentos.Documento;
import java.util.Optional;

public interface RepositorioDeDocumentos {
    Optional<Documento> buscar(String hash);

    /** Registra o documento, se ainda não estiver registrado. Documentos nunca mudam. */
    void registrar(Documento documento);
}
