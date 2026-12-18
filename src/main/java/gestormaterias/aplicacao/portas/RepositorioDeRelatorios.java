package gestormaterias.aplicacao.portas;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Consultas específicas de relatórios que não cabem na pesquisa de matérias. */
public interface RepositorioDeRelatorios {

    /** Quem fez uma ação, como registrado na auditoria. */
    record Responsavel(String login, String nome) {
        public String descricao() {
            return nome == null ? login : nome + " (" + login + ")";
        }
    }

    /**
     * Número escolhido manualmente (reutilização autorizada, §2), confirmado num protocolo ou
     * correção. Reservas descartadas não entram.
     *
     * @param tipoId nulo no escopo do protocolo geral
     * @param vigente o número continua com a matéria (senão, foi liberado depois)
     * @param usosAnteriores quantas vezes o mesmo número, no mesmo escopo, foi usado antes por outra matéria
     */
    record Reutilizacao(String atribuicaoId, int exercicio, String tipoId, int numero, String materiaId, String motivo,
            boolean vigente, Instant confirmadaEm, Instant encerradaEm, String motivoEncerramento,
            Optional<Responsavel> escolhidoPor, int usosAnteriores) {
    }

    /**
     * Números escolhidos manualmente, confirmados no período, do mais antigo ao mais recente.
     *
     * @param exercicio nulo para todos
     * @param de início (inclusive), nulo sem limite
     * @param ate fim (exclusive), nulo sem limite
     */
    List<Reutilizacao> reutilizacoes(Integer exercicio, Instant de, Instant ate);

    /**
     * Para cada matéria, quem fez cada correção, na ordem: o primeiro é o autor da versão 2, o
     * segundo, da versão 3, e assim por diante. A auditoria da correção é gravada na mesma
     * transação da versão nova.
     */
    Map<String, List<Responsavel>> responsaveisPelasCorrecoes(Collection<String> materiaIds);
}
