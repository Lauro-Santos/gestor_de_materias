package gestormaterias.aplicacao.portas;

import java.time.Instant;
import java.util.Optional;

/** Configurações do aplicativo guardadas no banco, por chave. */
public interface RepositorioDeConfiguracoes {
    Optional<String> ler(String chave);

    void gravar(String chave, String valor, Instant em);
}
