package gestormaterias.infraestrutura.pdf;

import gestormaterias.aplicacao.relatorios.Relatorio;
import gestormaterias.aplicacao.relatorios.Relatorio.Coluna;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * Relatório em PDF (§11): A4 deitado, cabeçalho com os dados da Câmara, título, filtros e
 * emissão; tabela com o cabeçalho das colunas repetido em cada página; linhas longas quebradas,
 * inclusive entre páginas; rodapé "Página x de y".
 */
public final class RelatorioEmPdf {
    private static final float MM = 72f / 25.4f;
    private static final float MARGEM = 12 * MM;
    private static final float RODAPE = 10 * MM;
    private static final PDRectangle PAGINA = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float CORPO = 8f;
    private static final float ENTRELINHA = 10f;
    private static final float RESPIRO = 2.5f;

    private final PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont negrito = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final Relatorio r;
    private final float[] larguras;
    private PDDocument doc;
    private PDPageContentStream cs;
    private float y;

    private RelatorioEmPdf(Relatorio r) {
        this.r = r;
        double soma = r.colunas().stream().mapToDouble(Coluna::peso).sum();
        float util = PAGINA.getWidth() - 2 * MARGEM;
        larguras = new float[r.colunas().size()];
        for (int i = 0; i < larguras.length; i++) {
            larguras[i] = (float) (util * r.colunas().get(i).peso() / soma);
        }
    }

    public static void gravar(Relatorio r, Path destino) {
        new RelatorioEmPdf(r).gravarEm(destino);
    }

    private void gravarEm(Path destino) {
        try (PDDocument d = new PDDocument()) {
            doc = d;
            novaPagina(true);
            tabela();
            notas();
            cs.close();
            rodapes();
            doc.getDocumentInformation().setTitle(r.titulo());
            doc.save(destino.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void novaPagina(boolean primeira) throws IOException {
        if (cs != null) {
            cs.close();
        }
        PDPage p = new PDPage(PAGINA);
        doc.addPage(p);
        cs = new PDPageContentStream(doc, p);
        y = PAGINA.getHeight() - MARGEM;
        float largura = PAGINA.getWidth() - 2 * MARGEM;
        if (primeira) {
            for (int i = 0; i < r.instituicao().size(); i++) {
                paragrafo(r.instituicao().get(i), i == 0 ? negrito : normal, i == 0 ? 11f : 9f, largura);
            }
            y -= r.instituicao().isEmpty() ? 0 : 6;
            paragrafo(r.titulo(), negrito, 14f, largura);
            y -= 3;
            for (String f : r.filtros()) {
                paragrafo(f, normal, 8.5f, largura);
            }
            paragrafo(r.emissao(), normal, 8.5f, largura);
            y -= 8;
        } else {
            paragrafo(r.titulo() + " (continuação)", negrito, 9f, largura);
            y -= 4;
        }
    }

    private void paragrafo(String texto, PDFont f, float tamanho, float largura) throws IOException {
        for (String linha : quebrar(texto, f, tamanho, largura)) {
            y -= tamanho * 1.3f;
            escrever(linha, f, tamanho, MARGEM, y);
        }
    }

    private void escrever(String s, PDFont f, float tamanho, float x, float yy) throws IOException {
        cs.beginText();
        cs.setFont(f, tamanho);
        cs.newLineAtOffset(x, yy);
        cs.showText(s);
        cs.endText();
    }

    private void cabecalhoDaTabela() throws IOException {
        List<List<String>> celulas = new ArrayList<>();
        int max = 1;
        for (int i = 0; i < larguras.length; i++) {
            List<String> l = quebrar(r.colunas().get(i).titulo(), negrito, CORPO, larguras[i] - 2 * RESPIRO);
            celulas.add(l);
            max = Math.max(max, l.size());
        }
        float altura = max * ENTRELINHA + 2 * RESPIRO;
        cs.setNonStrokingColor(0.88f, 0.90f, 0.94f);
        cs.addRect(MARGEM, y - altura, PAGINA.getWidth() - 2 * MARGEM, altura);
        cs.fill();
        cs.setNonStrokingColor(0f, 0f, 0f);
        celulas(celulas, 0, max, negrito);
        y -= altura;
    }

    private void tabela() throws IOException {
        cabecalhoDaTabela();
        if (r.linhas().isEmpty()) {
            y -= 4;
            paragrafo("Nenhuma matéria atende aos filtros.", normal, 9f, PAGINA.getWidth() - 2 * MARGEM);
            return;
        }
        for (List<Object> linha : r.linhas()) {
            List<List<String>> celulas = new ArrayList<>();
            int max = 1;
            for (int i = 0; i < larguras.length; i++) {
                Object v = linha.get(i);
                List<String> l = quebrar(v == null ? "" : v.toString(), normal, CORPO, larguras[i] - 2 * RESPIRO);
                celulas.add(l);
                max = Math.max(max, l.size());
            }
            int feitas = 0;
            while (feitas < max) {
                int cabem = (int) ((y - MARGEM - RODAPE - 2 * RESPIRO) / ENTRELINHA);
                // linha que cabe inteira numa página nova não é partida
                if (cabem < 1 || (feitas == 0 && cabem < max && max <= linhasPorPaginaNova())) {
                    novaPagina(false);
                    cabecalhoDaTabela();
                    continue;
                }
                int agora = Math.min(cabem, max - feitas);
                celulas(celulas, feitas, feitas + agora, normal);
                y -= agora * ENTRELINHA + 2 * RESPIRO;
                cs.setStrokingColor(0.75f, 0.75f, 0.75f);
                cs.setLineWidth(0.4f);
                cs.moveTo(MARGEM, y);
                cs.lineTo(PAGINA.getWidth() - MARGEM, y);
                cs.stroke();
                feitas += agora;
            }
        }
    }

    private int linhasPorPaginaNova() {
        return (int) ((PAGINA.getHeight() - 2 * MARGEM - RODAPE - 40) / ENTRELINHA);
    }

    private void celulas(List<List<String>> celulas, int de, int ate, PDFont f) throws IOException {
        float x = MARGEM;
        for (int i = 0; i < larguras.length; i++) {
            List<String> l = celulas.get(i);
            boolean direita = r.colunas().get(i).numerica();
            for (int k = de; k < Math.min(ate, l.size()); k++) {
                String s = l.get(k);
                float xx = direita ? x + larguras[i] - RESPIRO - f.getStringWidth(s) / 1000 * CORPO : x + RESPIRO;
                escrever(s, f, CORPO, xx, y - RESPIRO - (k - de + 1) * ENTRELINHA + 2);
            }
            x += larguras[i];
        }
    }

    private void notas() throws IOException {
        float largura = PAGINA.getWidth() - 2 * MARGEM;
        y -= 6;
        for (String n : r.notas()) {
            List<String> linhas = quebrar(n, normal, 8.5f, largura);
            if (y - linhas.size() * 8.5f * 1.3f < MARGEM + RODAPE) {
                novaPagina(false);
            }
            paragrafo(n, normal, 8.5f, largura);
        }
    }

    private void rodapes() throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream c = new PDPageContentStream(doc, doc.getPage(i), AppendMode.APPEND, true, true)) {
                String esq = GeradorDeSeloPdfBox.seguro(r.titulo(), normal);
                String dir = "Página " + (i + 1) + " de " + total;
                c.beginText();
                c.setFont(normal, 7.5f);
                c.newLineAtOffset(MARGEM, MARGEM);
                c.showText(esq);
                c.endText();
                c.beginText();
                c.setFont(normal, 7.5f);
                c.newLineAtOffset(PAGINA.getWidth() - MARGEM - normal.getStringWidth(dir) / 1000 * 7.5f, MARGEM);
                c.showText(dir);
                c.endText();
            }
        }
    }

    /** Quebra em linhas que cabem na largura; palavra maior que a linha é cortada. */
    static List<String> quebrar(String texto, PDFont f, float t, float largura) throws IOException {
        List<String> linhas = new ArrayList<>();
        for (String bruto : texto.split("\\R", -1)) {
            String paragrafo = GeradorDeSeloPdfBox.seguro(bruto.replace('\t', ' '), f);
            StringBuilder atual = new StringBuilder();
            for (String palavra : paragrafo.split(" ")) {
                String tentativa = atual.isEmpty() ? palavra : atual + " " + palavra;
                if (largura(tentativa, f, t) <= largura) {
                    atual = new StringBuilder(tentativa);
                    continue;
                }
                if (!atual.isEmpty()) {
                    linhas.add(atual.toString());
                }
                atual = new StringBuilder(palavra);
                while (atual.length() > 1 && largura(atual.toString(), f, t) > largura) {
                    int corte = atual.length() - 1;
                    while (corte > 1 && largura(atual.substring(0, corte), f, t) > largura) {
                        corte--;
                    }
                    linhas.add(atual.substring(0, corte));
                    atual = new StringBuilder(atual.substring(corte));
                }
            }
            linhas.add(atual.toString());
        }
        return linhas;
    }

    private static float largura(String s, PDFont f, float t) throws IOException {
        return f.getStringWidth(s) / 1000 * t;
    }
}
