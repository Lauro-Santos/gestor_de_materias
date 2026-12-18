package gestormaterias.infraestrutura.relatorios;

import gestormaterias.aplicacao.portas.ExportadorDeRelatorios;
import gestormaterias.aplicacao.relatorios.FormatoDeRelatorio;
import gestormaterias.aplicacao.relatorios.Relatorio;
import gestormaterias.infraestrutura.pdf.RelatorioEmPdf;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

/** Grava relatórios em PDF (PDFBox), CSV e XLSX (Apache POI). */
public final class ExportadorDeRelatoriosEmArquivo implements ExportadorDeRelatorios {

    @Override
    public void exportar(Relatorio r, FormatoDeRelatorio formato, Path destino, char separadorCsv) {
        switch (formato) {
            case PDF -> RelatorioEmPdf.gravar(r, destino);
            case CSV -> csv(r, destino, separadorCsv);
            case XLSX -> xlsx(r, destino);
        }
    }

    // ------------------------------------------------------------------ CSV

    /**
     * UTF-8 com BOM (para o Excel reconhecer os acentos), linhas terminadas em CRLF, aspas quando
     * preciso (RFC 4180). Só a tabela: cabeçalho e linhas, sem título nem notas.
     */
    static void csv(Relatorio r, Path destino, char sep) {
        try (Writer w = new BufferedWriter(new java.io.OutputStreamWriter(
                Files.newOutputStream(destino, StandardOpenOption.CREATE_NEW), StandardCharsets.UTF_8))) {
            w.write('\uFEFF');
            w.write(linhaCsv(r.colunas().stream().map(c -> (Object) c.titulo()).toList(), sep));
            for (List<Object> l : r.linhas()) {
                w.write(linhaCsv(l, sep));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String linhaCsv(List<Object> celulas, char sep) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < celulas.size(); i++) {
            if (i > 0) {
                b.append(sep);
            }
            Object v = celulas.get(i);
            b.append(v instanceof Integer n ? n.toString() : campoCsv(v == null ? "" : (String) v, sep));
        }
        return b.append("\r\n").toString();
    }

    /**
     * Texto que começa com "=", "+", "-", "@", tabulação ou retorno seria lido como fórmula por
     * planilhas (injeção de fórmula); recebe um apóstrofo na frente (§11).
     */
    static String campoCsv(String s, char sep) {
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.indexOf(sep) >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    // ------------------------------------------------------------------ XLSX

    /**
     * Uma planilha com cabeçalho institucional, título, filtros e emissão, a tabela com filtro
     * automático e o cabeçalho congelado, e as notas. Toda célula de texto é gravada como texto,
     * nunca como fórmula.
     */
    static void xlsx(Relatorio r, Path destino) {
        try (SXSSFWorkbook wb = new SXSSFWorkbook(200)) {
            wb.getXSSFWorkbook().getProperties().getCoreProperties().setTitle(r.titulo());
            Sheet sh = wb.createSheet(WorkbookUtil.createSafeSheetName(r.titulo()));
            Font fNegrito = wb.createFont();
            fNegrito.setBold(true);
            Font fTitulo = wb.createFont();
            fTitulo.setBold(true);
            fTitulo.setFontHeightInPoints((short) 14);
            CellStyle negrito = wb.createCellStyle();
            negrito.setFont(fNegrito);
            CellStyle titulo = wb.createCellStyle();
            titulo.setFont(fTitulo);
            CellStyle cabecalho = wb.createCellStyle();
            cabecalho.setFont(fNegrito);
            cabecalho.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            cabecalho.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            cabecalho.setBorderBottom(BorderStyle.THIN);
            cabecalho.setWrapText(true);
            cabecalho.setVerticalAlignment(VerticalAlignment.TOP);
            CellStyle texto = wb.createCellStyle();
            texto.setVerticalAlignment(VerticalAlignment.TOP);
            CellStyle textoLongo = wb.createCellStyle();
            textoLongo.setVerticalAlignment(VerticalAlignment.TOP);
            textoLongo.setWrapText(true);

            int n = 0;
            for (int i = 0; i < r.instituicao().size(); i++) {
                texto(sh.createRow(n++), 0, r.instituicao().get(i), i == 0 ? negrito : null);
            }
            texto(sh.createRow(n++), 0, r.titulo(), titulo);
            for (String f : r.filtros()) {
                texto(sh.createRow(n++), 0, f, null);
            }
            texto(sh.createRow(n++), 0, r.emissao(), null);
            n++;
            int linhaCabecalho = n;
            Row rc = sh.createRow(n++);
            for (int c = 0; c < r.colunas().size(); c++) {
                texto(rc, c, r.colunas().get(c).titulo(), cabecalho);
                sh.setColumnWidth(c, (int) Math.min(255 * 256, Math.round(r.colunas().get(c).peso() * 12 * 256)));
            }
            for (List<Object> l : r.linhas()) {
                Row row = sh.createRow(n++);
                for (int c = 0; c < l.size(); c++) {
                    Object v = l.get(c);
                    if (v instanceof Integer i) {
                        Cell cell = row.createCell(c);
                        cell.setCellValue(i);
                        cell.setCellStyle(texto);
                    } else {
                        texto(row, c, v == null ? "" : (String) v, r.colunas().get(c).peso() >= 2 ? textoLongo : texto);
                    }
                }
            }
            if (!r.linhas().isEmpty()) {
                sh.setAutoFilter(new CellRangeAddress(linhaCabecalho, n - 1, 0, r.colunas().size() - 1));
            }
            sh.createFreezePane(0, linhaCabecalho + 1);
            n++;
            for (String nota : r.notas()) {
                texto(sh.createRow(n++), 0, nota, null);
            }
            try (OutputStream out = Files.newOutputStream(destino, StandardOpenOption.CREATE_NEW)) {
                wb.write(out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void texto(Row row, int coluna, String valor, CellStyle estilo) {
        Cell c = row.createCell(coluna);
        c.setCellValue(valor); // texto: nunca interpretado como fórmula
        if (estilo != null) {
            c.setCellStyle(estilo);
        }
    }
}
