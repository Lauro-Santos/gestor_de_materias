package gestormaterias.aplicacao.relatorios;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Relatório pronto para exportar: cabeçalho institucional, título, filtros, emissão, uma
 * tabela e notas finais (§11). As células são texto ou número inteiro; nenhuma é fórmula.
 *
 * @param instituicao linhas com os dados da Câmara (vazia se não configurados)
 * @param filtros descrição dos filtros e do período, uma linha cada
 * @param emissao ex.: "Emitido em 18/12/2026 10:15 por Secretaria Legislativa"
 * @param notas totais e observações, depois da tabela
 */
public record Relatorio(List<String> instituicao, String titulo, List<String> filtros, String emissao,
        List<Coluna> colunas, List<List<Object>> linhas, List<String> notas) {

    /** Alinhamento e largura relativa de uma coluna. */
    public record Coluna(String titulo, double peso, boolean numerica) {
        public static Coluna texto(String titulo, double peso) {
            return new Coluna(titulo, peso, false);
        }

        public static Coluna numero(String titulo, double peso) {
            return new Coluna(titulo, peso, true);
        }
    }

    public Relatorio {
        instituicao = List.copyOf(instituicao);
        Objects.requireNonNull(titulo);
        filtros = List.copyOf(filtros);
        Objects.requireNonNull(emissao);
        colunas = List.copyOf(colunas);
        List<List<Object>> copia = new ArrayList<>();
        for (List<Object> l : linhas) {
            if (l.size() != colunas.size()) {
                throw new IllegalArgumentException("linha com " + l.size() + " células para " + colunas.size()
                        + " colunas");
            }
            for (Object o : l) {
                if (o != null && !(o instanceof String) && !(o instanceof Integer)) {
                    throw new IllegalArgumentException("célula deve ser texto ou inteiro: " + o.getClass());
                }
            }
            copia.add(java.util.Collections.unmodifiableList(new ArrayList<>(l)));
        }
        linhas = List.copyOf(copia);
        notas = List.copyOf(notas);
    }
}
