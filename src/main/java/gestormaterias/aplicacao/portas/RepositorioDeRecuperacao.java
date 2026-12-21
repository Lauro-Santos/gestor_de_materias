package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.identidade.CodigoDeRecuperacao;
import java.util.Optional;

/** Situação dos códigos de recuperação de acesso (§7). */
public interface RepositorioDeRecuperacao {
    Optional<CodigoDeRecuperacao.Estado> buscar(CodigoDeRecuperacao.Tipo tipo);

    void salvar(CodigoDeRecuperacao.Estado estado);
}
