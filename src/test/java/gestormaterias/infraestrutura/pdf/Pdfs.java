package gestormaterias.infraestrutura.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Calendar;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;

/** PDFs fictícios gerados na hora, para os testes. Nenhum documento real é usado. */
public final class Pdfs {
    private Pdfs() {}

    /** PDF simples com o texto em cada página; textos diferentes geram arquivos diferentes. */
    public static Path criar(Path arquivo, int paginas, String texto) {
        escrever(arquivo, bytes(paginas, texto));
        return arquivo;
    }

    public static byte[] bytes(int paginas, String texto) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            preencher(doc, paginas, texto);
            doc.getDocumentInformation().setCreationDate(null);
            doc.getDocumentInformation().setProducer(null);
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * PDF com uma assinatura (conteúdo criptográfico fictício: o analisador apenas conta
     * assinaturas, não as valida). Com {@code docMdp}, a assinatura é certificadora.
     */
    public static Path assinado(Path arquivo, String texto, Integer docMdp) {
        try (PDDocument doc = Loader.loadPDF(bytes(1, texto)); OutputStream out = Files.newOutputStream(arquivo)) {
            PDSignature sig = new PDSignature();
            sig.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            sig.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
            sig.setName("Signatário Fictício");
            sig.setSignDate(Calendar.getInstance());
            if (docMdp != null) {
                certificar(doc, sig, docMdp);
            }
            doc.addSignature(sig, conteudo -> {
                conteudo.readAllBytes();
                return new byte[64];
            });
            doc.saveIncremental(out);
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** PDF criptografado. Sem senha de abertura, abre normalmente (só com restrições). */
    public static Path protegido(Path arquivo, String texto, String senhaDeAbertura) {
        try (PDDocument doc = new PDDocument()) {
            preencher(doc, 1, texto);
            AccessPermission ap = new AccessPermission();
            ap.setCanModify(false);
            StandardProtectionPolicy politica = new StandardProtectionPolicy("dono-ficticio", senhaDeAbertura, ap);
            politica.setEncryptionKeyLength(128);
            doc.protect(politica);
            doc.save(arquivo.toFile());
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Páginas com tamanho, rotação e área visível (CropBox) diferentes, como em PDFs reais. */
    public static Path misto(Path arquivo) {
        try (PDDocument doc = new PDDocument()) {
            preencher(doc, 3, "Paginas mistas");
            doc.getPage(1).setRotation(90);
            PDPage terceira = doc.getPage(2);
            terceira.setMediaBox(new PDRectangle(0, 0, 842, 595)); // A4 deitada
            terceira.setCropBox(new PDRectangle(100, 50, 600, 450));
            doc.save(arquivo.toFile());
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path escrever(Path arquivo, byte[] conteudo) {
        try {
            Files.write(arquivo, conteudo);
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void preencher(PDDocument doc, int paginas, String texto) throws IOException {
        PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        for (int i = 1; i <= paginas; i++) {
            PDPage p = new PDPage(PDRectangle.A4);
            doc.addPage(p);
            try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                cs.beginText();
                cs.setFont(fonte, 12);
                cs.newLineAtOffset(72, 760);
                cs.showText(texto + " - pagina " + i);
                cs.endText();
            }
        }
    }

    /** Mesmo procedimento do exemplo oficial do PDFBox (SigUtils.setMDPPermission). */
    private static void certificar(PDDocument doc, PDSignature sig, int p) {
        COSDictionary params = new COSDictionary();
        params.setItem(COSName.TYPE, COSName.TRANSFORM_PARAMS);
        params.setInt(COSName.P, p);
        params.setName(COSName.V, "1.2");
        COSDictionary ref = new COSDictionary();
        ref.setItem(COSName.TYPE, COSName.SIG_REF);
        ref.setItem(COSName.TRANSFORM_METHOD, COSName.DOCMDP);
        ref.setItem(COSName.DIGEST_METHOD, COSName.getPDFName("SHA1"));
        ref.setItem(COSName.TRANSFORM_PARAMS, params);
        COSArray refs = new COSArray();
        refs.add(ref);
        sig.getCOSObject().setItem(COSName.REFERENCE, refs);
        COSDictionary catalogo = doc.getDocumentCatalog().getCOSObject();
        COSDictionary perms = new COSDictionary();
        perms.setItem(COSName.DOCMDP, sig);
        catalogo.setItem(COSName.PERMS, perms);
        catalogo.setNeedToBeUpdated(true);
        perms.setNeedToBeUpdated(true);
    }
}
