package poc;

import java.awt.geom.AffineTransform;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.UUID;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationRubberStamp;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;

/** Mesma especificação de poc/python/selo.py: anotação /Stamp vetorial, gravação incremental. */
public class Selo {
    static final float MM = 72f / 25.4f;
    static final float LARGURA = 75 * MM, ALTURA = 15 * MM, MARGEM = 10 * MM;
    static final String[] LINHAS = {
        "CÂMARA MUNICIPAL DE TESTE",
        "PROTOCOLO GERAL Nº 001/2026 - PL 001/2026",
        "15/12/2026 13:00",
    };

    public static void aplicar(File entrada, File saida) throws IOException {
        saida.getParentFile().mkdirs();
        try (PDDocument doc = Loader.loadPDF(entrada)) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            int i = 0;
            for (PDPage pagina : doc.getPages()) {
                int rotSelo = (i == 1) ? 90 : 0;
                PDRectangle caixa = pagina.getCropBox();
                int rotPagina = ((pagina.getRotation() % 360) + 360) % 360;
                float[] r = calcularRect(caixa, rotPagina, rotSelo);
                int angulo = (rotPagina + rotSelo) % 360;

                PDAppearanceStream ap = new PDAppearanceStream(doc);
                ap.setBBox(new PDRectangle(LARGURA, ALTURA));
                ap.setMatrix(matriz(angulo));
                PDResources res = new PDResources();
                res.put(COSName.getPDFName("Helv"), fonte);
                ap.setResources(res);
                try (PDPageContentStream cs = new PDPageContentStream(doc, ap)) {
                    cs.setStrokingColor(0.1f, 0.2f, 0.5f);
                    cs.setNonStrokingColor(0.1f, 0.2f, 0.5f);
                    cs.setLineWidth(0.8f);
                    cs.addRect(0.4f, 0.4f, LARGURA - 0.8f, ALTURA - 0.8f);
                    cs.stroke();
                    cs.beginText();
                    cs.setFont(fonte, 7.5f);
                    cs.setLeading(11);
                    cs.newLineAtOffset(5, ALTURA - 12);
                    for (String linha : LINHAS) {
                        cs.showText(linha);
                        cs.newLine();
                    }
                    cs.endText();
                }

                PDAnnotationRubberStamp selo = new PDAnnotationRubberStamp();
                selo.setName("ProtocoloCamara");
                selo.setRectangle(new PDRectangle(r[0], r[1], r[2] - r[0], r[3] - r[1]));
                selo.setPrinted(true);
                selo.setLocked(true);
                selo.setAnnotationName("protocolo-" + UUID.randomUUID().toString().replace("-", ""));
                selo.setContents(String.join(" | ", LINHAS));
                selo.setModifiedDate(Calendar.getInstance());
                selo.setPage(pagina);
                PDAppearanceDictionary apd = new PDAppearanceDictionary();
                apd.setNormalAppearance(ap);
                selo.setAppearance(apd);

                COSDictionary pageDict = pagina.getCOSObject();
                COSBase bruto = pageDict.getItem(COSName.ANNOTS);
                if (bruto instanceof COSObject obj && obj.getObject() instanceof COSArray arr) {
                    arr.add(selo);
                    arr.setNeedToBeUpdated(true);
                } else {
                    List<PDAnnotation> lista = new ArrayList<>(pagina.getAnnotations());
                    lista.add(selo);
                    pagina.setAnnotations(lista);
                }
                pageDict.setNeedToBeUpdated(true);
                i++;
            }
            // PDFBox 3 grava os objetos marcados com setNeedToBeUpdated e os novos que eles referenciam.
            // Passar também um conjunto explícito gerou xref com objeto duplicado (ver relatório).
            try (OutputStream out = new FileOutputStream(saida)) {
                doc.saveIncremental(out);
            }
        }
    }

    static AffineTransform matriz(int angulo) {
        return switch (angulo) {
            case 0 -> new AffineTransform(1, 0, 0, 1, 0, 0);
            case 90 -> new AffineTransform(0, 1, -1, 0, 0, 0);
            case 180 -> new AffineTransform(-1, 0, 0, -1, 0, 0);
            case 270 -> new AffineTransform(0, -1, 1, 0, 0, 0);
            default -> throw new IllegalArgumentException("ângulo " + angulo);
        };
    }

    static float[] visualParaUsuario(float u, float v, float w, float h, int rot) {
        return switch (rot) {
            case 0 -> new float[] {u, v};
            case 90 -> new float[] {w - v, u};
            case 180 -> new float[] {w - u, h - v};
            case 270 -> new float[] {v, h - u};
            default -> throw new IllegalArgumentException("rotação " + rot);
        };
    }

    static float[] calcularRect(PDRectangle caixa, int rotPagina, int rotSelo) {
        float w = caixa.getWidth(), h = caixa.getHeight();
        boolean deitada = rotPagina == 90 || rotPagina == 270;
        float visW = deitada ? h : w, visH = deitada ? w : h;
        boolean seloDeitado = rotSelo == 90 || rotSelo == 270;
        float sw = seloDeitado ? ALTURA : LARGURA, sh = seloDeitado ? LARGURA : ALTURA;
        float u1 = visW - MARGEM, u0 = u1 - sw, v1 = visH - MARGEM, v0 = v1 - sh;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float u : new float[] {u0, u1}) {
            for (float v : new float[] {v0, v1}) {
                float[] p = visualParaUsuario(u, v, w, h, rotPagina);
                float x = p[0] + caixa.getLowerLeftX(), y = p[1] + caixa.getLowerLeftY();
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            }
        }
        return new float[] {minX, minY, maxX, maxY};
    }
}
