package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.Sequencia;
import java.util.List;

/** Persistência das sequências de numeração. Usado sempre dentro de uma {@link UnidadeDeTrabalho}. */
public interface RepositorioDeSequencias {

    /** Carrega a sequência do escopo; se ainda não existir, devolve uma sequência vazia. */
    Sequencia carregar(Escopo escopo);

    /** Grava o estado atual do agregado, incluindo atribuições novas e transições. */
    void salvar(Sequencia sequencia);

    /** Reservas não consolidadas em qualquer escopo (para recuperação após falha). */
    List<Atribuicao> reservasPendentes();
}
