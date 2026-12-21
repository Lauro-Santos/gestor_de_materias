package gestormaterias.aplicacao.semelhanca;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.semelhanca.LeiSemelhante;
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
    private final transient List<LeiSemelhante> leis;

    public SemelhancasAConfirmar(List<Semelhanca> semelhancas) {
        this(semelhancas, List.of());
    }

    public SemelhancasAConfirmar(List<Semelhanca> semelhancas, List<LeiSemelhante> leis) {
        super(mensagem(semelhancas.size(), leis.size()));
        this.semelhancas = List.copyOf(semelhancas);
        this.leis = List.copyOf(leis);
    }

    private static String mensagem(int materias, int leis) {
        String m = materias == 0 ? null : materias == 1 ? "1 matéria com ementa semelhante"
                : materias + " matérias com ementa semelhante";
        String l = leis == 0 ? null : leis == 1 ? "1 lei do acervo com ementa semelhante"
                : leis + " leis do acervo com ementa semelhante";
        return "há " + (m == null ? l : l == null ? m : m + " e " + l) + "; confira antes de seguir";
    }

    /** Leis do acervo semelhantes (só nos tipos que comparam com as leis, como Projeto de Lei). */
    public List<LeiSemelhante> leis() {
        return leis;
    }

    public List<Semelhanca> semelhancas() {
        return semelhancas;
    }
}
