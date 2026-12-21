package gestormaterias.aplicacao.portas;

import java.nio.file.Path;
import java.util.List;

/** Lê planilhas CSV e XLSX como texto, para a importação de leis (§9). */
public interface LeitorDePlanilhas {
    /** Sem leitor: a importação de planilhas fica indisponível (montagens de teste). */
    LeitorDePlanilhas AUSENTE = arquivo -> {
        throw new gestormaterias.dominio.ErroDeDominio("a importação de planilhas não está disponível");
    };

    /**
     * Linhas da primeira aba (XLSX) ou do arquivo (CSV), cada célula como texto (datas em
     * dd/mm/aaaa, números inteiros sem casas decimais).
     *
     * @throws gestormaterias.dominio.ErroDeDominio se o arquivo não puder ser lido ou não for CSV/XLSX
     */
    List<List<String>> ler(Path arquivo);
}
