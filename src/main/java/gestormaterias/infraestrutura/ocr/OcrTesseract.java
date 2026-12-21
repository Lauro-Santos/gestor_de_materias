package gestormaterias.infraestrutura.ocr;

import com.sun.jna.Pointer;
import gestormaterias.aplicacao.portas.ReconhecedorDeTexto;
import gestormaterias.dominio.documentos.PaginaReconhecida;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import net.sourceforge.tess4j.ITessAPI.TessBaseAPI;
import net.sourceforge.tess4j.ITessAPI.TessPageSegMode;
import net.sourceforge.tess4j.TessAPI;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * OCR com o Tesseract (API em C, pelo Tess4J), no próprio computador; nada sai da máquina. Cada
 * página é desenhada pelo PDFBox em tons de cinza a 300 dpi e entregue ao Tesseract com o modelo
 * de português ({@code tessdata/por.traineddata}, guardado no aplicativo e conferido pelo SHA-256).
 *
 * <p>Usa a interface {@link TessAPI} (ligação tardia), que só procura as funções chamadas: assim
 * funciona com a biblioteca do Tess4J no Windows (Tesseract 5.5) e com a do sistema no Linux
 * (Tesseract 5.3 no Ubuntu 24.04).
 */
public final class OcrTesseract implements ReconhecedorDeTexto {
    static final String IDIOMA = "por";
    static final String SHA256_DO_IDIOMA = "c4932b937207a9514b7514d518b931a99938c02a28a5a5a553f8599ed58b7deb";

    /** Resolução do OCR (REFERÊNCIA: a recomendada pelo Tesseract para texto de documento). */
    static final float DPI = 300f;

    /** Página muito grande é desenhada com resolução menor, até este número de pixels (REFERÊNCIA). */
    static final long MAXIMO_DE_PIXELS = 40_000_000L;

    private final Path tessdata;
    private Optional<String> indisponivel;

    /** @param pastaDoOcr pasta onde o modelo de português é guardado (dentro da pasta de dados) */
    public OcrTesseract(Path pastaDoOcr) {
        this.tessdata = pastaDoOcr.resolve("tessdata");
    }

    @Override
    public synchronized Optional<String> indisponivel() {
        if (indisponivel == null) {
            indisponivel = verificar();
        }
        return indisponivel;
    }

    private Optional<String> verificar() {
        try {
            prepararIdioma();
        } catch (IOException | RuntimeException e) {
            return Optional.of("o modelo de português do OCR não pôde ser preparado (" + e.getMessage() + ")");
        }
        try {
            String versao = TessAPI.INSTANCE.TessVersion();
            return versao == null ? Optional.of("a biblioteca do Tesseract não respondeu") : Optional.empty();
        } catch (LinkageError e) {
            return Optional.of("a biblioteca do Tesseract não foi encontrada neste computador (" + e.getMessage() + ")");
        }
    }

    /** Versão da biblioteca do Tesseract em uso, se disponível. */
    public Optional<String> versao() {
        return indisponivel().isPresent() ? Optional.empty() : Optional.ofNullable(TessAPI.INSTANCE.TessVersion());
    }

    private void prepararIdioma() throws IOException {
        Path destino = tessdata.resolve(IDIOMA + ".traineddata");
        if (Files.isRegularFile(destino) && SHA256_DO_IDIOMA.equals(sha256(destino))) {
            return;
        }
        Files.createDirectories(tessdata);
        Path parcial = tessdata.resolve(IDIOMA + ".traineddata.parcial");
        try (InputStream in = OcrTesseract.class.getResourceAsStream("/tessdata/" + IDIOMA + ".traineddata")) {
            if (in == null) {
                throw new IOException("o modelo não está no aplicativo");
            }
            Files.copy(in, parcial, StandardCopyOption.REPLACE_EXISTING);
        }
        if (!SHA256_DO_IDIOMA.equals(sha256(parcial))) {
            Files.deleteIfExists(parcial);
            throw new IOException("o modelo guardado no aplicativo está corrompido");
        }
        Files.move(parcial, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static String sha256(Path arquivo) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(arquivo)) {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) {
                    md.update(b, 0, n);
                }
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Uma chamada por vez: o Tesseract não é usado em paralelo aqui. */
    @Override
    public synchronized List<PaginaReconhecida> reconhecer(Path pdf, List<Integer> paginas) {
        indisponivel().ifPresent(motivo -> {
            throw new PdfInvalido("OCR indisponível: " + motivo);
        });
        TessAPI api = TessAPI.INSTANCE;
        List<PaginaReconhecida> r = new ArrayList<>(paginas.size());
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PDFRenderer desenho = new PDFRenderer(doc);
            TessBaseAPI h = api.TessBaseAPICreate();
            try {
                if (api.TessBaseAPIInit3(h, tessdata.toString(), IDIOMA) != 0) {
                    throw new PdfInvalido("o OCR não conseguiu carregar o modelo de português");
                }
                api.TessBaseAPISetPageSegMode(h, TessPageSegMode.PSM_AUTO);
                for (int n : paginas) {
                    if (n < 1 || n > doc.getNumberOfPages()) {
                        throw new IllegalArgumentException("página inexistente: " + n);
                    }
                    float dpi = dpi(doc.getPage(n - 1));
                    BufferedImage img = desenho.renderImageWithDPI(n - 1, dpi, ImageType.GRAY);
                    api.TessBaseAPISetImage(h, cinza(img), img.getWidth(), img.getHeight(), 1, img.getWidth());
                    api.TessBaseAPISetSourceResolution(h, Math.round(dpi));
                    Pointer p = api.TessBaseAPIGetUTF8Text(h);
                    String texto = "";
                    if (p != null) {
                        texto = p.getString(0, "UTF-8");
                        api.TessDeleteText(p);
                    }
                    int confianca = Math.clamp(api.TessBaseAPIMeanTextConf(h), 0, 100);
                    api.TessBaseAPIClear(h);
                    r.add(new PaginaReconhecida(n, texto, confianca));
                }
            } finally {
                api.TessBaseAPIEnd(h);
                api.TessBaseAPIDelete(h);
            }
        } catch (InvalidPasswordException e) {
            throw new PdfInvalido("o PDF está protegido por senha de abertura");
        } catch (IOException e) {
            throw new PdfInvalido("o PDF não pôde ser desenhado para o OCR (" + e.getMessage() + ")");
        }
        return r;
    }

    private static float dpi(PDPage pagina) {
        PDRectangle caixa = pagina.getCropBox();
        double pixels = (caixa.getWidth() / 72.0 * DPI) * (caixa.getHeight() / 72.0 * DPI);
        if (pixels <= MAXIMO_DE_PIXELS || pixels <= 0) {
            return DPI;
        }
        return (float) (DPI * Math.sqrt(MAXIMO_DE_PIXELS / pixels));
    }

    /** Pixels em tons de cinza, uma linha após a outra, sem preenchimento (o que o Tesseract espera). */
    private static ByteBuffer cinza(BufferedImage img) {
        int w = img.getWidth();
        int hgt = img.getHeight();
        ByteBuffer buf = ByteBuffer.allocateDirect(w * hgt);
        Raster raster = img.getRaster();
        int[] linha = new int[w];
        for (int y = 0; y < hgt; y++) {
            raster.getSamples(0, y, w, 1, 0, linha);
            for (int x = 0; x < w; x++) {
                buf.put((byte) linha[x]);
            }
        }
        buf.flip();
        return buf;
    }
}
