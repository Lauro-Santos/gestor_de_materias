package gestormaterias.infraestrutura.planilhas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LeitorDePlanilhasPoiTest {
    @TempDir
    Path pasta;

    final LeitorDePlanilhasPoi leitor = new LeitorDePlanilhasPoi();

    @Test
    void csvUtf8ComBomAspasEQuebraDeLinha() throws Exception {
        Path f = pasta.resolve("leis.csv");
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] corpo = "tipo;número;ano;ementa\r\nLei;12;2020;\"Dispõe sobre \"\"Praça\"\";\nem duas linhas\"\r\n"
                .getBytes(StandardCharsets.UTF_8);
        byte[] tudo = new byte[bom.length + corpo.length];
        System.arraycopy(bom, 0, tudo, 0, 3);
        System.arraycopy(corpo, 0, tudo, 3, corpo.length);
        Files.write(f, tudo);
        List<List<String>> l = leitor.ler(f);
        assertEquals(List.of("tipo", "número", "ano", "ementa"), l.get(0));
        assertEquals(List.of("Lei", "12", "2020", "Dispõe sobre \"Praça\";\nem duas linhas"), l.get(1));
    }

    @Test
    void csvDoExcelEmWindows1252ComVirgula() throws Exception {
        Path f = pasta.resolve("leis.csv");
        Files.write(f, "tipo,numero,ano,ementa\nLei,3,2021,Institui a Semana da Música\n"
                .getBytes(Charset.forName("windows-1252")));
        List<List<String>> l = leitor.ler(f);
        assertEquals("Institui a Semana da Música", l.get(1).get(3));
        Path tab = pasta.resolve("tab.txt");
        Files.writeString(tab, "tipo\tnumero\tano\tementa\nLei\t3\t2021\tx, y; z\n");
        assertEquals(List.of("Lei", "3", "2021", "x, y; z"), leitor.ler(tab).get(1));
    }

    @Test
    void xlsxComDataENumero() throws Exception {
        Path f = pasta.resolve("leis.xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(f)) {
            Sheet s = wb.createSheet("Leis");
            Row h = s.createRow(0);
            String[] cab = {"tipo", "número", "ano", "ementa", "publicação"};
            for (int i = 0; i < cab.length; i++) {
                h.createCell(i).setCellValue(cab[i]);
            }
            Row r = s.createRow(2); // linha 2 vazia no meio
            r.createCell(0).setCellValue("Lei Complementar");
            r.createCell(1).setCellValue(15);
            r.createCell(2).setCellValue(2022);
            r.createCell(3).setCellValue("Dispõe sobre o plano diretor.");
            CellStyle data = wb.createCellStyle();
            data.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            r.createCell(4).setCellValue(LocalDate.of(2022, 4, 7));
            r.getCell(4).setCellStyle(data);
            wb.write(out);
        }
        List<List<String>> l = leitor.ler(f);
        assertEquals(List.of(), l.get(1));
        assertEquals(List.of("Lei Complementar", "15", "2022", "Dispõe sobre o plano diretor.", "07/04/2022"), l.get(2));
    }

    @Test
    void formatosRecusados() throws Exception {
        Path xls = pasta.resolve("antiga.xls");
        Files.writeString(xls, "x");
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> leitor.ler(xls));
        assertTrue(e.getMessage().contains(".xlsx"), e.getMessage());
        Path falsa = pasta.resolve("falsa.xlsx");
        Files.writeString(falsa, "não é planilha");
        assertThrows(ErroDeDominio.class, () -> leitor.ler(falsa));
        assertThrows(ErroDeDominio.class, () -> leitor.ler(pasta.resolve("nao-existe.csv")));
    }
}
