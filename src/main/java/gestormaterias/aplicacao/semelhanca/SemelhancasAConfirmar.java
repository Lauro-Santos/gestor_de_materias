package gestormaterias.aplicacao.semelhanca;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.semelhanca.Semelhanca;
import java.util.List;

/**
 * Há matérias com ementa semelhante que a pessoa ainda não confirmou ter visto (§8: alerta e
 * decisão humana). A tela mostra a lista e, se a pessoa decidir seguir, repete a operação
 * informando os ids conferidos.
 */
public final class SemelhancasAConfirmar extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    private final transient List<Semelhanca> semelhancas;

    public SemelhancasAConfirmar(List<Semelhanca> semelhancas) {
        super(semelhancas.size() == 1 ? "há 1 matéria com ementa semelhante; confira antes de seguir"
                : "há " + semelhancas.size() + " matérias com ementa semelhante; confira antes de seguir");
        this.semelhancas = List.copyOf(semelhancas);
    }

    public List<Semelhanca> semelhancas() {
        return semelhancas;
    }
}
