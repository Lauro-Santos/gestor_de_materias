package gestormaterias.aplicacao.portas;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;

/**
 * Vetores já calculados pelo modelo de IA, por modelo e SHA-256 do texto: cada ementa é
 * processada uma vez só. São dados derivados: apagar não perde nada, só obriga a recalcular.
 */
public interface RepositorioDeVetores {
    Map<String, float[]> buscar(String modelo, Collection<String> hashes);

    void guardar(String modelo, String hash, float[] vetor, Instant em);
}
