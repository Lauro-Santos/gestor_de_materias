package gestormaterias.infraestrutura.pdf;

import gestormaterias.aplicacao.portas.GeradorDeSelo;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.DadosDoComprovante;
import gestormaterias.dominio.selo.DesenhoVetorial;
import gestormaterias.dominio.selo.LogoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationRubberStamp;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * Selo como anotação /Stamp vetorial e imprimível, com aparência própria, gravada por
 * atualização incremental — a técnica validada na prova de conceito (poc/RELATORIO.md). A página
 * em si não é reconstruída nem rasterizada.
 *
 * <p>A posição é calculada sobre a área visível (CropBox) e a rotação da página, para que a
 * célula escolhida corresponda ao que o usuário vê. O desenho é feito no tamanho natural e o
 * visualizador o ajusta ao retângulo da anotação, já com escala e rotação.
 */
public final class GeradorDeSeloPdfBox implements GeradorDeSelo {
    static final float MM = 72f / 25.4f;
    /** Prefixo do nome das anotações de selo, usado também na conferência. */
    static final String PREFIXO = "protocolo-camara-";
    private static final float COR_R = 0.10f, COR_G = 0.20f, COR_B = 0.50f;
    /** REFERÊNCIA: cinza claro da logo (o branco do desenho continua branco). */
    private static final float CINZA_CLARO = 0.62f;
    /** Folga da logo até a borda do selo e até o texto. */
    private static final float FOLGA_DA_LOGO = (float) (1.5 * 72 / 25.4);

    @Override
    public void selar(Path original, Path destino, ConfiguracaoDoSelo cfg, ConteudoDoSelo conteudo) {
        int paginas;
        try (PDDocument doc = Loader.loadPDF(original.toFile())) {
            // PDF assinado pode receber o selo (revisão incremental, que não toca nos bytes
            // assinados); quem decide se ele é entregue é a validação das assinaturas (§4).
            if (doc.isEncrypted()) {
                throw new IllegalStateException("PDF protegido recebe comprovante, não selo");
            }
            paginas = doc.getNumberOfPages();
            cfg.exigirPaginas(paginas);
            PDFont negrito = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            int n = 0;
            for (PDPage pagina : doc.getPages()) {
                n++;
                aplicar(doc, pagina, n, cfg.modelo(), cfg.posicaoDaPagina(n), conteudo, normal, negrito);
            }
            try (OutputStream out = Files.newOutputStream(destino)) {
                doc.saveIncremental(out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao aplicar o selo", e);
        }
        conferir(original, destino, paginas);
    }

    /**
     * Conferência conservadora usando a aparência do original (texto, vetores, imagens e
     * anotações visíveis). Renderiza apenas para analisar, nunca para criar o PDF protocolado.
     * Uma página de cada vez, no máximo 4096 px por lado, a até 144 dpi.
     */
    @Override
    public List<Integer> paginasSobrepostas(Path original, ConfiguracaoDoSelo cfg, ConteudoDoSelo conteudo) {
        List<Integer> paginas = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(original.toFile())) {
            cfg.exigirPaginas(doc.getNumberOfPages());
            PDFRenderer renderer = new PDFRenderer(doc);
            int n = 0;
            for (PDPage pagina : doc.getPages()) {
                n++;
                PosicaoDoSelo pos = cfg.posicaoDaPagina(n);
                PDRectangle caixa = pagina.getCropBox();
                int rot = Math.floorMod(pagina.getRotation(), 360);
                float w = (float) (conteudo.larguraMm(cfg.modelo()) * MM) * pos.escala() / 100f;
                float h = (float) (conteudo.alturaMm(cfg.modelo()) * MM) * pos.escala() / 100f;
                float[] area = retanguloVisual(caixa, rot, pos, w, h, n);
                float escala = Math.min(2f, 4096f / Math.max(caixa.getWidth(), caixa.getHeight()));
                BufferedImage img = renderer.renderImage(n - 1, escala, ImageType.RGB);
                try {
                    // Arredondamento para dentro: não acusa conteúdo só fora do selo.
                    int x0 = Math.max(0, (int) Math.ceil(area[0] * escala));
                    int y0 = Math.max(0, (int) Math.ceil(area[1] * escala));
                    int x1 = Math.min(img.getWidth(), (int) Math.floor((area[0] + area[2]) * escala));
                    int y1 = Math.min(img.getHeight(), (int) Math.floor((area[1] + area[3]) * escala));
                    if (x0 >= x1 || y0 >= y1 || temConteudo(img, x0, y0, x1, y1)) {
                        paginas.add(n);
                    }
                } finally {
                    img.flush();
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível verificar a sobreposição do selo", e);
        }
        return List.copyOf(paginas);
    }

    private static boolean temConteudo(BufferedImage img, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int rgb = img.getRGB(x, y);
                // Tolera apenas pixels quase brancos; fundos coloridos e scans podem gerar alerta.
                if (((rgb >>> 16) & 255) < 250 || ((rgb >>> 8) & 255) < 250 || (rgb & 255) < 250) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void aplicar(PDDocument doc, PDPage pagina, int numero, ModeloDeSelo modelo, PosicaoDoSelo pos,
            ConteudoDoSelo conteudo, PDFont normal, PDFont negrito) throws IOException {
        float largura = (float) (conteudo.larguraMm(modelo) * MM);
        float altura = (float) (conteudo.alturaMm(modelo) * MM);
        List<String> linhas = conteudo.linhas(modelo);
        PDRectangle caixa = pagina.getCropBox();
        int rotPagina = ((pagina.getRotation() % 360) + 360) % 360;
        float[] r = retangulo(caixa, rotPagina, pos, largura * pos.escala() / 100f, altura * pos.escala() / 100f, numero);

        PDAppearanceStream ap = new PDAppearanceStream(doc);
        ap.setBBox(new PDRectangle(largura, altura));
        ap.setMatrix(matriz((rotPagina + pos.rotacao()) % 360));
        PDResources res = new PDResources();
        res.put(COSName.getPDFName("Helv"), normal);
        res.put(COSName.getPDFName("HeBo"), negrito);
        ap.setResources(res);
        try (PDPageContentStream cs = new PDPageContentStream(doc, ap)) {
            desenhar(cs, modelo, largura, altura, conteudo, normal, negrito);
        }

        PDAnnotationRubberStamp selo = new PDAnnotationRubberStamp();
        selo.setName("ProtocoloCamara");
        selo.setRectangle(new PDRectangle(r[0], r[1], r[2] - r[0], r[3] - r[1]));
        selo.setPrinted(true);
        selo.setLocked(true);
        selo.setReadOnly(true);
        selo.setAnnotationName(PREFIXO + numero);
        selo.setContents(String.join(" | ", linhas));
        selo.setPage(pagina);
        PDAppearanceDictionary apd = new PDAppearanceDictionary();
        apd.setNormalAppearance(ap);
        selo.setAppearance(apd);

        // Anotações existentes são preservadas; o array indireto é atualizado no lugar (ver PoC).
        COSDictionary dict = pagina.getCOSObject();
        COSBase bruto = dict.getItem(COSName.ANNOTS);
        if (bruto instanceof COSObject obj && obj.getObject() instanceof COSArray arr) {
            arr.add(selo);
            arr.setNeedToBeUpdated(true);
        } else {
            List<PDAnnotation> lista = new ArrayList<>(pagina.getAnnotations());
            lista.add(selo);
            pagina.setAnnotations(lista);
        }
        dict.setNeedToBeUpdated(true);
    }

    /** Uma linha de texto do selo: fonte, tamanho e distância até a linha anterior. */
    private record Linha(String texto, PDFont fonte, float tamanho, float entrelinha) {}

    private static void desenhar(PDPageContentStream cs, ModeloDeSelo modelo, float w, float h, ConteudoDoSelo c,
            PDFont normal, PDFont negrito) throws IOException {
        // APROVADO (2026-12-18): fundo branco em todos os modelos, para o selo ficar legível sobre o
        // conteúdo da página (que fica escondido embaixo dele)
        cs.setNonStrokingColor(1f, 1f, 1f);
        cs.addRect(0, 0, w, h);
        cs.fill();
        cs.setStrokingColor(COR_R, COR_G, COR_B);
        cs.setNonStrokingColor(COR_R, COR_G, COR_B);
        List<Linha> linhas = new ArrayList<>();
        for (String cab : c.cabecalho(modelo)) {
            linhas.add(new Linha(cab, normal, 6.5f, (float) (ConteudoDoSelo.MM_POR_LINHA_DE_CABECALHO * MM)));
        }
        List<String> essenciais = c.essenciais(modelo);
        switch (modelo) {
            case INSTITUCIONAL -> {
                cs.setLineWidth(0.8f);
                cs.addRect(0.4f, 0.4f, w - 0.8f, h - 0.8f);
                cs.stroke();
                for (int i = 0; i < essenciais.size(); i++) {
                    linhas.add(new Linha(essenciais.get(i), i == 0 ? negrito : normal, 7.5f, 11f));
                }
                float[] area = logo(cs, c.logo(modelo).orElse(null), 5, w - 5, h);
                texto(cs, linhas, area[0], area[1], h);
            }
            case MINIMALISTA -> {
                cs.setLineWidth(1.6f);
                cs.moveTo(1.5f, 3);
                cs.lineTo(1.5f, h - 3);
                cs.stroke();
                for (int i = 0; i < essenciais.size(); i++) {
                    linhas.add(new Linha(essenciais.get(i), i == 0 ? negrito : normal, 8f, 13f));
                }
                float[] area = logo(cs, c.logo(modelo).orElse(null), 7, w - 3, h);
                texto(cs, linhas, area[0], area[1], h);
            }
            case COMPACTO_EM_LINHA -> {
                for (String e : essenciais) {
                    linhas.add(new Linha(e, normal, 7f, 9f));
                }
                texto(cs, linhas, 2, w - 4, h);
            }
        }
    }

    /**
     * Desenha a logo, se houver, entre {@code inicio} e {@code fim} (à esquerda ou à direita) e
     * devolve onde o texto começa e a largura que sobra para ele.
     */
    private static float[] logo(PDPageContentStream cs, LogoDoSelo logo, float inicio, float fim, float h)
            throws IOException {
        if (logo == null) {
            return new float[] {inicio, fim - inicio};
        }
        DesenhoVetorial d = logo.desenho();
        float lh = (h - 2 * FOLGA_DA_LOGO) * logo.tamanho() / 100f;
        float lw = (float) (lh * d.proporcao());
        float maxW = (float) ((fim - inicio) * LogoDoSelo.FRACAO_MAXIMA_DA_LARGURA);
        if (lw > maxW) {
            lw = maxW;
            lh = (float) (lw / d.proporcao());
        }
        float x0 = logo.lado() == LogoDoSelo.Lado.ESQUERDA ? inicio : fim - lw;
        float y0 = (h - lh) / 2;
        desenharLogo(cs, logo, x0, y0, lw, lh);
        float texto = lw + 2 * FOLGA_DA_LOGO;
        return logo.lado() == LogoDoSelo.Lado.ESQUERDA
                ? new float[] {inicio + texto, fim - inicio - texto}
                : new float[] {inicio, fim - inicio - texto};
    }

    /** Formas da logo no retângulo dado, com a proporção do SVG, recortadas na área visível (viewBox). */
    static void desenharLogo(PDPageContentStream cs, LogoDoSelo logo, float x0, float y0, float lw, float lh)
            throws IOException {
        DesenhoVetorial d = logo.desenho();
        float[] base = logo.cor() == LogoDoSelo.Cor.CINZA_CLARO
                ? new float[] {CINZA_CLARO, CINZA_CLARO, CINZA_CLARO} : new float[] {COR_R, COR_G, COR_B};
        double s = lh / d.altura();
        cs.saveGraphicsState();
        // y do SVG cresce para baixo: espelha e leva o topo da área visível ao topo do retângulo
        cs.transform(new Matrix((float) s, 0, 0, (float) -s, (float) (x0 - d.x() * s), (float) (y0 + lh + d.y() * s)));
        cs.addRect((float) d.x(), (float) d.y(), (float) d.largura(), (float) d.altura());
        cs.clip();
        for (DesenhoVetorial.Forma f : d.formas()) {
            // cor, largura e transparência antes do caminho: dentro dele o PDF só aceita operadores de caminho
            boolean translucida = f.opacidadeDoPreenchimento() < 1 || f.opacidadeDoContorno() < 1;
            if (translucida) {
                cs.saveGraphicsState();
                PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
                gs.setNonStrokingAlphaConstant((float) f.opacidadeDoPreenchimento());
                gs.setStrokingAlphaConstant((float) f.opacidadeDoContorno());
                cs.setGraphicsStateParameters(gs);
            }
            if (f.preenchimento() != null) {
                float[] cor = tom(base, f.preenchimento());
                cs.setNonStrokingColor(cor[0], cor[1], cor[2]);
            }
            if (f.contorno() != null) {
                float[] cor = tom(base, f.contorno());
                cs.setStrokingColor(cor[0], cor[1], cor[2]);
                cs.setLineWidth((float) f.larguraDoContorno());
            }
            for (DesenhoVetorial.Segmento sg : f.segmentos()) {
                double[] p = sg.pontos();
                switch (sg.tipo()) {
                    case MOVER -> cs.moveTo((float) p[0], (float) p[1]);
                    case LINHA -> cs.lineTo((float) p[0], (float) p[1]);
                    case CURVA -> cs.curveTo((float) p[0], (float) p[1], (float) p[2], (float) p[3], (float) p[4],
                            (float) p[5]);
                    case FECHAR -> cs.closePath();
                }
            }
            if (f.preenchimento() != null && f.contorno() != null) {
                if (f.parImpar()) {
                    cs.fillAndStrokeEvenOdd();
                } else {
                    cs.fillAndStroke();
                }
            } else if (f.preenchimento() != null) {
                if (f.parImpar()) {
                    cs.fillEvenOdd();
                } else {
                    cs.fill();
                }
            } else {
                cs.stroke();
            }
            if (translucida) {
                cs.restoreGraphicsState();
            }
        }
        cs.restoreGraphicsState();
    }

    /** Recoloração: o preto vira a cor escolhida, o branco continua branco, os meios-tons ficam entre eles. */
    static float[] tom(float[] base, double luminosidade) {
        float l = (float) luminosidade;
        return new float[] {base[0] + (1 - base[0]) * l, base[1] + (1 - base[1]) * l, base[2] + (1 - base[2]) * l};
    }

    /** Bloco de linhas centralizado na altura; fonte reduzida se a linha não couber na largura. */
    private static void texto(PDPageContentStream cs, List<Linha> linhas, float x, float larguraUtil, float h)
            throws IOException {
        float bloco = linhas.getFirst().tamanho();
        for (int i = 1; i < linhas.size(); i++) {
            bloco += linhas.get(i).entrelinha();
        }
        float y = (h + bloco) / 2 - linhas.getFirst().tamanho() * 0.8f;
        for (int i = 0; i < linhas.size(); i++) {
            Linha l = linhas.get(i);
            if (i > 0) {
                y -= l.entrelinha();
            }
            String s = seguro(l.texto(), l.fonte());
            float t = l.tamanho();
            float largura = l.fonte().getStringWidth(s) / 1000 * t;
            if (largura > larguraUtil) {
                t = t * larguraUtil / largura;
            }
            cs.beginText();
            cs.setFont(l.fonte(), t);
            cs.newLineAtOffset(x, y);
            cs.showText(s);
            cs.endText();
        }
    }

    /** Troca por "?" caracteres que a fonte padrão não tem (a fonte embutida virá com o modelo final). */
    static String seguro(String s, PDFont fonte) {
        StringBuilder b = new StringBuilder();
        s.codePoints().forEach(cp -> {
            String c = new String(Character.toChars(cp));
            try {
                fonte.encode(c);
                b.append(c);
            } catch (IOException | IllegalArgumentException e) {
                b.append('?');
            }
        });
        return b.toString();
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

    /** Ponto (u, v) da página como é vista (origem embaixo à esquerda) para o espaço do PDF. */
    static float[] visualParaUsuario(float u, float v, float w, float h, int rot) {
        return switch (rot) {
            case 0 -> new float[] {u, v};
            case 90 -> new float[] {w - v, u};
            case 180 -> new float[] {w - u, h - v};
            case 270 -> new float[] {v, h - u};
            default -> throw new IllegalArgumentException("rotação " + rot);
        };
    }

    /** Retângulo da anotação, em coordenadas do PDF, para a célula escolhida ou a posição livre. */
    static float[] retangulo(PDRectangle caixa, int rotPagina, PosicaoDoSelo pos, float largura, float altura,
            int numeroDaPagina) {
        float w = caixa.getWidth(), h = caixa.getHeight();
        float[] a = retanguloVisual(caixa, rotPagina, pos, largura, altura, numeroDaPagina);
        float visH = rotPagina == 90 || rotPagina == 270 ? w : h;
        float u0 = a[0], v0 = visH - a[1] - a[3], sw = a[2], sh = a[3];
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float u : new float[] {u0, u0 + sw}) {
            for (float v : new float[] {v0, v0 + sh}) {
                float[] p = visualParaUsuario(u, v, w, h, rotPagina);
                float x = p[0] + caixa.getLowerLeftX(), y = p[1] + caixa.getLowerLeftY();
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
        }
        return new float[] {minX, minY, maxX, maxY};
    }

    /** Retângulo na imagem visível, origem no canto superior esquerdo, em pontos. */
    static float[] retanguloVisual(PDRectangle caixa, int rotPagina, PosicaoDoSelo pos, float largura,
            float altura, int numeroDaPagina) {
        float w = caixa.getWidth(), h = caixa.getHeight();
        boolean deitada = rotPagina == 90 || rotPagina == 270;
        float visW = deitada ? h : w, visH = deitada ? w : h;
        float sw = pos.emPe() ? altura : largura, sh = pos.emPe() ? largura : altura;
        float u0, v0;
        if (pos.livre()) {
            u0 = (float) (pos.esquerdaMm() * MM);
            v0 = visH - (float) (pos.topoMm() * MM) - sh;
            if (u0 + sw > visW + 0.01f || v0 < -0.01f) {
                throw new ErroDeDominio("o selo não cabe inteiro na página " + numeroDaPagina + " na posição livre ("
                        + pos.descricao() + "); a página tem " + Math.round(visW / MM) + " × " + Math.round(visH / MM)
                        + " mm. Ajuste a posição dessa página");
            }
        } else {
            float margem = (float) (PosicaoDoSelo.MARGEM_MM * MM);
            if (sw + 2 * margem > visW + 0.01f || sh + 2 * margem > visH + 0.01f) {
                throw new ErroDeDominio("o selo não cabe na página " + numeroDaPagina + " com escala " + pos.escala()
                        + "% e rotação " + pos.rotacao() + "°; reduza a escala ou gire o selo");
            }
            u0 = switch (pos.coluna()) {
                case 0 -> margem;
                case 1 -> (visW - sw) / 2;
                default -> visW - margem - sw;
            };
            v0 = switch (pos.linha()) {
                case 0 -> visH - margem - sh;
                case 1 -> (visH - sh) / 2;
                default -> margem;
            };
        }
        return new float[] {u0, visH - v0 - sh, sw, sh};
    }

    /**
     * Conferência após gerar: o arquivo novo começa exatamente com os bytes do original
     * (atualização incremental), tem as mesmas páginas e um selo em cada uma.
     */
    private static void conferir(Path original, Path gerado, int paginas) {
        try {
            long tamanho = Files.size(original);
            if (Files.size(gerado) <= tamanho) {
                throw new IllegalStateException("o PDF com selo não é maior que o original");
            }
            try (InputStream a = new BufferedInputStream(Files.newInputStream(original));
                    InputStream b = new BufferedInputStream(Files.newInputStream(gerado))) {
                for (long i = 0; i < tamanho; i++) {
                    if (a.read() != b.read()) {
                        throw new IllegalStateException("o PDF com selo alterou bytes do original (posição " + i + ")");
                    }
                }
            }
            try (PDDocument doc = Loader.loadPDF(gerado.toFile())) {
                if (doc.getNumberOfPages() != paginas) {
                    throw new IllegalStateException("o PDF com selo mudou o número de páginas");
                }
                int n = 0;
                for (PDPage p : doc.getPages()) {
                    n++;
                    String nome = PREFIXO + n;
                    boolean achou = false;
                    for (PDAnnotation an : p.getAnnotations()) {
                        achou |= an instanceof PDAnnotationRubberStamp && nome.equals(an.getAnnotationName())
                                && an.getNormalAppearanceStream() != null;
                    }
                    if (!achou) {
                        throw new IllegalStateException("selo ausente na página " + n + " do PDF gerado");
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao conferir o PDF com selo", e);
        }
    }

    // ------------------------------------------------------------------ comprovante

    @Override
    public void comprovante(Path destino, DadosDoComprovante d, boolean previa) {
        PDFont negrito = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage p = new PDPage(PDRectangle.A4);
            doc.addPage(p);
            float x = 25 * MM, largura = PDRectangle.A4.getWidth() - 50 * MM;
            List<Object[]> l = new ArrayList<>(); // {fonte, tamanho, texto, espaço antes}
            for (int i = 0; i < d.instituicao().size(); i++) {
                l.add(new Object[] {i == 0 ? negrito : normal, i == 0 ? 12f : 10f, d.instituicao().get(i), i == 0 ? 0f : 1f});
            }
            l.add(new Object[] {negrito, 16f, "COMPROVANTE DE PROTOCOLO", d.instituicao().isEmpty() ? 0f : 14f});
            if (previa) {
                l.add(new Object[] {negrito, 11f, "PRÉVIA - SEM VALOR DE PROTOCOLO", 4f});
            }
            l.add(new Object[] {negrito, 12f, "Protocolo geral nº " + d.protocoloGeral() + "   -   " + d.identificacao(), 14f});
            campo(l, normal, negrito, "Tipo", d.tipo());
            campo(l, normal, negrito, "Data e hora oficial", d.dataHora());
            campo(l, normal, negrito, "Autoria", String.join("; ", d.autores()));
            campo(l, normal, negrito, "Ementa", d.ementa());
            l.add(new Object[] {negrito, 11f, "Documento protocolado", 14f});
            campo(l, normal, negrito, "Arquivo", d.nomeArquivo());
            campo(l, normal, negrito, "Páginas", String.valueOf(d.paginas()));
            campo(l, normal, negrito, "Assinaturas digitais encontradas", String.valueOf(d.assinaturas()));
            campo(l, normal, negrito, "SHA-256 do arquivo", d.hashOriginal());
            if (d.motivo() != null) {
                campo(l, normal, negrito, "Selo não aplicado", d.motivo());
            }
            l.add(new Object[] {normal, 9f, "O documento foi recebido e arquivado sem nenhuma alteração, para preservar "
                    + "o arquivo e as suas assinaturas digitais. Por isso este comprovante é emitido em separado, sem "
                    + "selo no documento. A impressão digital SHA-256 acima identifica o arquivo exato que foi "
                    + "protocolado.", 14f});
            try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                float y = PDRectangle.A4.getHeight() - 25 * MM;
                for (Object[] item : l) {
                    PDFont f = (PDFont) item[0];
                    float t = (Float) item[1];
                    y -= (Float) item[3];
                    for (String linha : quebrar(seguro((String) item[2], f), f, t, largura)) {
                        y -= t * 1.35f;
                        cs.beginText();
                        cs.setFont(f, t);
                        cs.newLineAtOffset(x, y);
                        cs.showText(linha);
                        cs.endText();
                    }
                }
            }
            doc.getDocumentInformation().setTitle("Comprovante de protocolo " + d.protocoloGeral());
            doc.save(destino.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao gerar o comprovante", e);
        }
    }

    private static void campo(List<Object[]> l, PDFont normal, PDFont negrito, String rotulo, String valor) {
        l.add(new Object[] {normal, 10f, rotulo + ": " + (valor == null ? "" : valor), 3f});
    }

    private static List<String> quebrar(String texto, PDFont f, float t, float largura) throws IOException {
        List<String> linhas = new ArrayList<>();
        StringBuilder atual = new StringBuilder();
        for (String palavra : texto.split(" ")) {
            String tentativa = atual.isEmpty() ? palavra : atual + " " + palavra;
            if (f.getStringWidth(tentativa) / 1000 * t <= largura || atual.isEmpty()) {
                atual = new StringBuilder(tentativa);
                while (f.getStringWidth(atual.toString()) / 1000 * t > largura && atual.length() > 1) {
                    // palavra maior que a linha (ex.: o hash): corta
                    int corte = atual.length() - 1;
                    while (corte > 1 && f.getStringWidth(atual.substring(0, corte)) / 1000 * t > largura) {
                        corte--;
                    }
                    linhas.add(atual.substring(0, corte));
                    atual = new StringBuilder(atual.substring(corte));
                }
            } else {
                linhas.add(atual.toString());
                atual = new StringBuilder(palavra);
            }
        }
        if (!atual.isEmpty()) {
            linhas.add(atual.toString());
        }
        return linhas;
    }
}
