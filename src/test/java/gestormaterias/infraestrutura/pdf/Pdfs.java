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
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.List;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/** PDFs fictícios gerados na hora, para os testes. Nenhum documento real é usado. */
public final class Pdfs {
    /**
     * Logo fictícia para testes e demonstrações: um escudo com uma estrela vazada e um arco. Não
     * representa nenhuma instituição real.
     */
    public static final String LOGO_FICTICIA = """
            <?xml version="1.0" encoding="UTF-8"?>
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 80 100" width="80" height="100">
              <title>Brasão fictício de teste</title>
              <path d="M5 5 H75 V55 C75 80 40 95 40 95 C40 95 5 80 5 55 Z" fill="#1a1a1a"/>
              <path fill="#ffffff" d="M40 18 L46 36 L65 36 L50 47 L56 65 L40 54 L24 65 L30 47 L15 36 L34 36 Z"/>
              <g transform="translate(40 78)"><path d="M-18 0 A18 9 0 0 0 18 0" fill="none" stroke="#fff" stroke-width="3"/></g>
            </svg>
            """;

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

    /**
     * PDF com assinatura criptográfica de verdade (CMS destacado, como o Gov.br), feita com um
     * certificado de teste autoassinado gerado na hora. Com {@code docMdp}, a assinatura é
     * certificadora; com {@code marcaVisivel}, tem um retângulo visível na página 1.
     */
    public static Path assinadoDeVerdade(Path arquivo, String texto, Integer docMdp, PDRectangle marcaVisivel) {
        escrever(arquivo, bytes(1, texto));
        return assinarDeNovo(arquivo, docMdp, marcaVisivel);
    }

    /** Acrescenta uma assinatura (revisão incremental) ao arquivo, no próprio lugar. */
    public static Path assinarDeNovo(Path arquivo, Integer docMdp, PDRectangle marcaVisivel) {
        try {
            byte[] atual = Files.readAllBytes(arquivo);
            try (PDDocument doc = Loader.loadPDF(atual);
                    OutputStream out = Files.newOutputStream(arquivo)) {
                out.write(atual);
                PDSignature sig = new PDSignature();
                sig.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
                sig.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
                sig.setName("Signatario Ficticio");
                sig.setSignDate(Calendar.getInstance());
                if (docMdp != null) {
                    certificar(doc, sig, docMdp);
                }
                SignatureOptions opcoes = new SignatureOptions();
                opcoes.setPreferredSignatureSize(16 * 1024);
                if (marcaVisivel != null) {
                    opcoes.setVisualSignature(new ByteArrayInputStream(modeloVisivel(marcaVisivel)));
                    opcoes.setPage(0);
                }
                doc.addSignature(sig, assinador(), opcoes);
                ByteArrayOutputStream incremento = new ByteArrayOutputStream();
                doc.saveIncremental(incremento);
                out.write(incremento.toByteArray(), atual.length, incremento.size() - atual.length);
                opcoes.close();
            }
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Altera um byte dentro do trecho assinado, sem estragar a estrutura do PDF. */
    public static Path adulterar(Path arquivo) {
        try {
            byte[] b = Files.readAllBytes(arquivo);
            // Segunda linha do PDF: comentário binário ("%âãÏÓ"), coberto pela assinatura.
            String t = new String(b, java.nio.charset.StandardCharsets.ISO_8859_1);
            int i = t.indexOf('%', 1) + 1;
            if (i <= 0 || (b[i] & 0x80) == 0) {
                throw new IllegalStateException("PDF sem comentário binário na segunda linha");
            }
            b[i] ^= 1;
            Files.write(arquivo, b);
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Credencial(KeyPair chaves, X509Certificate certificado) {}

    private static Credencial credencial;

    private static synchronized Credencial credencial() {
        if (credencial == null) {
            try {
                KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
                g.initialize(2048);
                KeyPair k = g.generateKeyPair();
                X500Name nome = new X500Name("CN=Signatario Ficticio, O=Teste");
                Date inicio = new Date(System.currentTimeMillis() - 86_400_000L);
                Date fim = new Date(System.currentTimeMillis() + 365L * 86_400_000L);
                var cert = new JcaX509v3CertificateBuilder(nome, BigInteger.valueOf(System.nanoTime()), inicio, fim, nome,
                        k.getPublic()).build(new JcaContentSignerBuilder("SHA256withRSA").build(k.getPrivate()));
                credencial = new Credencial(k, new JcaX509CertificateConverter().getCertificate(cert));
            } catch (GeneralSecurityException | OperatorCreationException e) {
                throw new IllegalStateException(e);
            }
        }
        return credencial;
    }

    private static SignatureInterface assinador() {
        Credencial c = credencial();
        return conteudo -> {
            try {
                CMSSignedDataGenerator gen = new CMSSignedDataGenerator();
                gen.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                        .build(new JcaContentSignerBuilder("SHA256withRSA").build(c.chaves().getPrivate()), c.certificado()));
                gen.addCertificates(new JcaCertStore(List.of(c.certificado())));
                return gen.generate(new CMSProcessableByteArray(conteudo.readAllBytes()), false).getEncoded();
            } catch (GeneralSecurityException | OperatorCreationException | CMSException e) {
                throw new IOException(e);
            }
        };
    }

    /** Modelo de assinatura visível (mesmo procedimento do exemplo CreateVisibleSignature2 do PDFBox). */
    private static byte[] modeloVisivel(PDRectangle rect) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage(PDRectangle.A4));
            PDAcroForm form = new PDAcroForm(doc);
            doc.getDocumentCatalog().setAcroForm(form);
            PDSignatureField campo = new PDSignatureField(form);
            PDAnnotationWidget widget = campo.getWidgets().get(0);
            form.setSignaturesExist(true);
            form.setAppendOnly(true);
            form.getCOSObject().setDirect(true);
            form.getFields().add(campo);
            widget.setRectangle(rect);
            PDFormXObject x = new PDFormXObject(new PDStream(doc));
            x.setResources(new PDResources());
            x.setFormType(1);
            x.setBBox(new PDRectangle(rect.getWidth(), rect.getHeight()));
            PDAppearanceDictionary ap = new PDAppearanceDictionary();
            ap.getCOSObject().setDirect(true);
            PDAppearanceStream as = new PDAppearanceStream(x.getCOSObject());
            ap.setNormalAppearance(as);
            widget.setAppearance(ap);
            try (PDPageContentStream cs = new PDPageContentStream(doc, as)) {
                cs.setNonStrokingColor(0.2f, 0.4f, 0.2f);
                cs.addRect(0, 0, rect.getWidth(), rect.getHeight());
                cs.fill();
            }
            doc.save(out);
            return out.toByteArray();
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

    /**
     * Uma página por item; cada item pode ter várias linhas (separadas por \n). Item {@code null}
     * gera página só com um desenho, como uma página digitalizada (sem texto).
     */
    public static Path comTexto(Path arquivo, String... paginas) {
        try (PDDocument doc = new PDDocument()) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String texto : paginas) {
                PDPage p = new PDPage(PDRectangle.A4);
                doc.addPage(p);
                try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                    if (texto == null) {
                        cs.setNonStrokingColor(0.6f, 0.6f, 0.6f);
                        cs.addRect(72, 300, 450, 400);
                        cs.fill();
                        continue;
                    }
                    cs.beginText();
                    cs.setFont(fonte, 12);
                    cs.setLeading(16);
                    cs.newLineAtOffset(72, 760);
                    for (String linha : texto.split("\n")) {
                        cs.showText(linha);
                        cs.newLine();
                    }
                    cs.endText();
                }
            }
            doc.save(arquivo.toFile());
            return arquivo;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * PDF "digitalizado": cada página é só uma imagem (300 dpi, tons de cinza) com o texto
     * desenhado, sem texto no PDF, como sai de um escâner. Item {@code null}: página em branco.
     * Linhas separadas por \n.
     */
    public static Path digitalizado(Path arquivo, String... paginas) {
        try (PDDocument doc = new PDDocument()) {
            int w = 2480;
            int h = 3508; // A4 a 300 dpi
            for (String texto : paginas) {
                java.awt.image.BufferedImage img =
                        new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
                java.awt.Graphics2D g = img.createGraphics();
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, w, h);
                if (texto != null) {
                    g.setColor(java.awt.Color.BLACK);
                    g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g.setFont(new java.awt.Font(java.awt.Font.SERIF, java.awt.Font.PLAIN, 50)); // 12 pt a 300 dpi
                    int y = 400;
                    for (String linha : texto.split("\n")) {
                        g.drawString(linha, 300, y);
                        y += 75;
                    }
                }
                g.dispose();
                PDPage p = new PDPage(PDRectangle.A4);
                doc.addPage(p);
                var imagem = org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc, img);
                try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                    cs.drawImage(imagem, 0, 0, PDRectangle.A4.getWidth(), PDRectangle.A4.getHeight());
                }
            }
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

    /** Pixels cinza (a cor "cinza claro" da logo) na metade esquerda e na direita do selo da página 1. */
    public static int[] cinzaNasMetades(java.nio.file.Path pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(pdf.toFile())) {
            var pagina = doc.getPage(0);
            var r = pagina.getAnnotations().getLast().getRectangle();
            float escala = 3;
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(doc).renderImage(0, escala);
            float alturaDaPagina = pagina.getMediaBox().getHeight();
            int x0 = (int) (r.getLowerLeftX() * escala), x1 = (int) (r.getUpperRightX() * escala);
            int y0 = (int) ((alturaDaPagina - r.getUpperRightY()) * escala), y1 = (int) ((alturaDaPagina - r.getLowerLeftY()) * escala);
            int meio = (x0 + x1) / 2;
            int[] n = new int[2];
            for (int x = x0; x < x1; x++) {
                for (int y = y0; y < y1; y++) {
                    int rgb = img.getRGB(x, y);
                    int rr = (rgb >> 16) & 0xff, g = (rgb >> 8) & 0xff, b = rgb & 0xff;
                    if (Math.abs(rr - g) < 6 && Math.abs(g - b) < 6 && rr > 145 && rr < 172) {
                        n[x < meio ? 0 : 1]++;
                    }
                }
            }
            return n;
        }
    }
}
