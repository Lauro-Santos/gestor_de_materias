package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import java.util.List;
import java.util.Map;

/** Pesquisa de matérias pela versão vigente (§11). Devolve os ids na ordem pedida. */
public interface RepositorioDePesquisa {

    /**
     * Uma página do resultado e o total de matérias que atendem ao filtro.
     *
     * @param trechos com pesquisa no texto do PDF: por matéria, trecho do texto com as palavras
     *     encontradas entre colchetes
     */
    record Resultado(List<String> ids, int total, Map<String, String> trechos) {
        public Resultado {
            ids = List.copyOf(ids);
            trechos = Map.copyOf(trechos);
        }

        public Resultado(List<String> ids, int total) {
            this(ids, total, Map.of());
        }
    }

    /**
     * @param calendario converte o período (datas locais) em instantes no fuso institucional
     * @param limite quantos ids devolver; {@link Integer#MAX_VALUE} para todos
     */
    Resultado pesquisar(FiltroDeMaterias filtro, CalendarioInstitucional calendario, int deslocamento, int limite);
}
