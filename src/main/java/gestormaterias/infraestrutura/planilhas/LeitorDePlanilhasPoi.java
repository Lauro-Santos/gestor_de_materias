package gestormaterias.infraestrutura.planilhas;

import gestormaterias.aplicacao.portas.LeitorDePlanilhas;
import gestormaterias.dominio.ErroDeDominio;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * CSV (UTF-8, ou Windows-1252 como o Excel grava em português; separador ponto e vírgula,
 * vírgula ou tabulação, descoberto pelo cabeçalho) e XLSX (primeira aba, com Apache POI).
 */
public final class LeitorDePlanilhasPoi implements LeitorDePlanilhas {
    /** Tamanho máximo da planilha (REFERÊNCIA). */
    public static final long MAXIMO_DE_BYTES = 50L * 1024 * 1024;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    @Override
    public List<List<String>> ler(Path arquivo) {
        String nome = arquivo.getFileName() == null ? "" : arquivo.getFileName().toString().toLowerCase(Locale.ROOT);
        try {
            if (!Files.isRegularFile(arquivo)) {
                throw new ErroDeDominio("arquivo não encontrado: " + arquivo);
            }
            if (Files.size(arquivo) > MAXIMO_DE_BYTES) {
                throw new ErroDeDominio("a planilha passa de 50 MB");
            }
            if (nome.endsWith(".csv") || nome.endsWith(".txt")) {
                return csv(texto(Files.readAllBytes(arquivo)));
            }
            if (nome.endsWith(".xlsx")) {
                return xlsx(arquivo);
            }
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível ler a planilha: " + e.getMessage());
        }
        throw new ErroDeDominio("formato não aceito: use uma planilha .xlsx ou .csv"
                + (nome.endsWith(".xls") ? " (no Excel, \"Salvar como\" Pasta de Trabalho do Excel .xlsx)" : ""));
    }

    // ------------------------------------------------------------------ CSV

    static String texto(byte[] bytes) {
        int inicio = bytes.length >= 3 && (bytes[0] & 0xff) == 0xEF && (bytes[1] & 0xff) == 0xBB
                && (bytes[2] & 0xff) == 0xBF ? 3 : 0;
        ByteBuffer b = ByteBuffer.wrap(bytes, inicio, bytes.length - inicio);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(b).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, inicio, bytes.length - inicio, Charset.forName("windows-1252"));
        }
    }

    static List<List<String>> csv(String texto) {
        char sep = separador(texto);
        List<List<String>> linhas = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i < texto.length(); i++) {
            char ch = texto.charAt(i);
            if (aspas) {
                if (ch == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        aspas = false;
                    }
                } else {
                    campo.append(ch);
                }
            } else if (ch == '"' && campo.isEmpty()) {
                aspas = true;
            } else if (ch == sep) {
                atual.add(campo.toString());
                campo.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                atual.add(campo.toString());
                campo.setLength(0);
                linhas.add(atual);
                atual = new ArrayList<>();
            } else {
                campo.append(ch);
            }
        }
        if (!campo.isEmpty() || !atual.isEmpty()) {
            atual.add(campo.toString());
            linhas.add(atual);
        }
        return linhas;
    }

    /** O separador mais frequente fora de aspas na primeira linha (ponto e vírgula, se empatar). */
    static char separador(String texto) {
        int pv = 0;
        int virgula = 0;
        int tab = 0;
        boolean aspas = false;
        for (int i = 0; i < texto.length(); i++) {
            char ch = texto.charAt(i);
            if (ch == '"') {
                aspas = !aspas;
            } else if (!aspas && (ch == '\n' || ch == '\r')) {
                break;
            } else if (!aspas) {
                switch (ch) {
                    case ';' -> pv++;
                    case ',' -> virgula++;
                    case '\t' -> tab++;
                    default -> { }
                }
            }
        }
        if (tab > pv && tab > virgula) {
            return '\t';
        }
        return virgula > pv ? ',' : ';';
    }

    // ------------------------------------------------------------------ XLSX

    private static List<List<String>> xlsx(Path arquivo) throws IOException {
        try (InputStream in = Files.newInputStream(arquivo); XSSFWorkbook wb = new XSSFWorkbook(in)) {
            if (wb.getNumberOfSheets() == 0) {
                return List.of();
            }
            Sheet aba = wb.getSheetAt(0);
            List<List<String>> linhas = new ArrayList<>();
            for (int r = 0; r <= aba.getLastRowNum(); r++) {
                Row row = aba.getRow(r);
                List<String> l = new ArrayList<>();
                if (row != null) {
                    for (int c = 0; c < Math.max(0, row.getLastCellNum()); c++) {
                        l.add(celula(row.getCell(c)));
                    }
                }
                linhas.add(l);
            }
            return linhas;
        } catch (org.apache.poi.ooxml.POIXMLException | org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException e) {
            throw new ErroDeDominio("o arquivo não é uma planilha .xlsx válida");
        }
    }

    private static String celula(Cell c) {
        if (c == null) {
            return "";
        }
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        return switch (t) {
            case STRING -> c.getStringCellValue();
            case BOOLEAN -> c.getBooleanCellValue() ? "sim" : "não";
            case NUMERIC -> DateUtil.isCellDateFormatted(c)
                    ? c.getLocalDateTimeCellValue().toLocalDate().format(DATA)
                    : BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
            default -> "";
        };
    }
}
