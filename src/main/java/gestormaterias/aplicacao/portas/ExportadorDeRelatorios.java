package gestormaterias.aplicacao.portas;

import gestormaterias.aplicacao.relatorios.FormatoDeRelatorio;
import gestormaterias.aplicacao.relatorios.Relatorio;
import java.nio.file.Path;

/** Grava um relatório em PDF, CSV ou XLSX. */
public interface ExportadorDeRelatorios {
    /**
     * Grava em {@code destino}, que não deve existir.
     *
     * @param separadorCsv separador de colunas do CSV (ignorado nos demais formatos)
     */
    void exportar(Relatorio relatorio, FormatoDeRelatorio formato, Path destino, char separadorCsv);
}
