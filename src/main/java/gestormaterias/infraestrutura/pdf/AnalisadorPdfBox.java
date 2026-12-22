package gestormaterias.infraestrutura.pdf;

import gestormaterias.aplicacao.portas.AnalisadorDePdf;
import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import java.util.ArrayList;
import java.util.List;

/**
 * Leitura do PDF com o Apache PDFBox, sem alterar nada. Conta páginas e assinaturas e lê o
 * nível de certificação (DocMDP), que decide se o selo poderá ser aplicado (§4).
 *
 * <p>Contar assinaturas não é validá-las: a validação criptográfica e a das alterações
 * permitidas fica para o módulo do selo.
 */
public final class AnalisadorPdfBox implements AnalisadorDePdf {
    /** A especificação admite o cabeçalho até 1024 bytes após o início do arquivo. */
    private static final int LIMITE_CABECALHO = 1024;

    @Override
    public AnaliseDePdf analisar(Path arquivo) {
        exigirCabecalho(arquivo);
        try (PDDocument doc = Loader.loadPDF(arquivo.toFile())) {
            int paginas = doc.getNumberOfPages();
            if (paginas == 0) {
                throw new PdfInvalido("o PDF não tem páginas");
            }
            int assinaturas = doc.getSignatureDictionaries().size();
            return new AnaliseDePdf(paginas, assinaturas, nivelDocMdp(doc), doc.isEncrypted());
        } catch (InvalidPasswordException e) {
            throw new PdfInvalido("o PDF está protegido por senha de abertura; peça ao autor uma cópia sem senha");
        } catch (IOException e) {
            throw new PdfInvalido("o PDF está danificado ou não pôde ser lido (" + e.getMessage() + ")");
        }
    }

    @Override
    public List<String> textoPorPagina(Path arquivo) {
        exigirCabecalho(arquivo);
        try (PDDocument doc = Loader.loadPDF(arquivo.toFile())) {
            PDFTextStripper leitor = new PDFTextStripper();
            leitor.setLineSeparator("\n");
            leitor.setPageEnd("");
            List<String> paginas = new ArrayList<>(doc.getNumberOfPages());
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                leitor.setStartPage(i);
                leitor.setEndPage(i);
                paginas.add(leitor.getText(doc));
            }
            return paginas;
        } catch (InvalidPasswordException e) {
            throw new PdfInvalido("o PDF está protegido por senha de abertura");
        } catch (IOException | RuntimeException e) {
            throw new PdfInvalido("o texto do PDF não pôde ser lido (" + e.getMessage() + ")");
        }
    }

    @Override
    public ImagemDePagina desenharPagina(Path arquivo, int pagina, float pontosPorPolegada) {
        exigirCabecalho(arquivo);
        try (PDDocument doc = Loader.loadPDF(arquivo.toFile())) {
            if (pagina < 1 || pagina > doc.getNumberOfPages()) {
                throw new PdfInvalido("o PDF não tem a página " + pagina);
            }
            org.apache.pdfbox.pdmodel.PDPage p = doc.getPage(pagina - 1);
            // a mesma caixa (CropBox) e rotação que o gerador do selo usa
            org.apache.pdfbox.pdmodel.common.PDRectangle caixa = p.getCropBox();
            int rot = ((p.getRotation() % 360) + 360) % 360;
            boolean deitada = rot == 90 || rot == 270;
            double mm = 72.0 / 25.4;
            double largura = (deitada ? caixa.getHeight() : caixa.getWidth()) / mm;
            double altura = (deitada ? caixa.getWidth() : caixa.getHeight()) / mm;
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(doc)
                    .renderImageWithDPI(pagina - 1, pontosPorPolegada, org.apache.pdfbox.rendering.ImageType.RGB);
            java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", png);
            return new ImagemDePagina(png.toByteArray(), largura, altura);
        } catch (InvalidPasswordException e) {
            throw new PdfInvalido("o PDF está protegido por senha de abertura");
        } catch (IOException | RuntimeException e) {
            if (e instanceof PdfInvalido pi) {
                throw pi;
            }
            throw new PdfInvalido("a página " + pagina + " não pôde ser desenhada (" + e.getMessage() + ")");
        }
    }

    private static void exigirCabecalho(Path arquivo) {
        byte[] inicio;
        try (InputStream in = Files.newInputStream(arquivo)) {
            inicio = in.readNBytes(LIMITE_CABECALHO);
        } catch (IOException e) {
            throw new PdfInvalido("não foi possível ler o arquivo: " + e.getMessage());
        }
        if (!new String(inicio, StandardCharsets.ISO_8859_1).contains("%PDF-")) {
            throw new PdfInvalido("o arquivo não é um PDF");
        }
    }

    /**
     * Nível P da assinatura certificadora: catálogo → /Perms → /DocMDP → /Reference →
     * /TransformParams → /P. Ausente o /P, vale 2 (ISO 32000-1, 12.8.2.2).
     */
    private static Integer nivelDocMdp(PDDocument doc) {
        COSDictionary perms = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.PERMS);
        if (perms == null) {
            return null;
        }
        COSDictionary assinatura = perms.getCOSDictionary(COSName.DOCMDP);
        if (assinatura == null) {
            return null;
        }
        COSArray referencias = assinatura.getCOSArray(COSName.REFERENCE);
        if (referencias == null) {
            return null;
        }
        for (COSBase b : referencias) {
            COSBase item = b instanceof COSObject o ? o.getObject() : b;
            if (item instanceof COSDictionary ref
                    && COSName.DOCMDP.equals(ref.getCOSName(COSName.TRANSFORM_METHOD))) {
                COSDictionary params = ref.getCOSDictionary(COSName.TRANSFORM_PARAMS);
                int p = params == null ? 2 : params.getInt(COSName.P, 2);
                return p >= 1 && p <= 3 ? p : 2;
            }
        }
        return null;
    }
}
