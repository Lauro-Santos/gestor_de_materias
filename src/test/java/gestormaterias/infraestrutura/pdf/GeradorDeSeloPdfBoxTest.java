package gestormaterias.infraestrutura.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.DadosDoComprovante;
import gestormaterias.dominio.selo.LogoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import gestormaterias.dominio.selo.PosicaoDoSelo;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GeradorDeSeloPdfBoxTest {
    static final ConteudoDoSelo CONTEUDO = new ConteudoDoSelo("045/2026", "PL 012/2026", "15/12/2026 10:15");

    final GeradorDeSeloPdfBox gerador = new GeradorDeSeloPdfBox();

    @TempDir
    Path pasta;

    @Test
    void detectaTextoImagemEConteudoVetorialComRotacaoECropBox() throws Exception {
        Path original = pasta.resolve("ocupado.pdf");
        var cfg = ConfiguracaoDoSelo.PADRAO
                .comAjuste(2, PosicaoDoSelo.livre(30, 20, 90, 80))
                .comAjuste(3, new PosicaoDoSelo(5, 180, 120));
        try (PDDocument doc = new PDDocument()) {
            for (int i = 0; i < 4; i++) {
                var pagina = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4);
                doc.addPage(pagina);
                if (i == 1) {
                    pagina.setRotation(90);
                    pagina.setCropBox(new org.apache.pdfbox.pdmodel.common.PDRectangle(30, 40, 500, 700));
                } else if (i == 2) {
                    pagina.setRotation(270);
                }
                var pos = cfg.posicaoDaPagina(i + 1);
                float[] r = GeradorDeSeloPdfBox.retangulo(pagina.getCropBox(), pagina.getRotation(), pos,
                        (float) (CONTEUDO.larguraMm(cfg.modelo()) * GeradorDeSeloPdfBox.MM * pos.escala() / 100),
                        (float) (CONTEUDO.alturaMm(cfg.modelo()) * GeradorDeSeloPdfBox.MM * pos.escala() / 100), i + 1);
                float x = (r[0] + r[2]) / 2, y = (r[1] + r[3]) / 2;
                try (var cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, pagina)) {
                    if (i == 0) {
                        cs.beginText();
                        cs.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                                org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 10);
                        cs.newLineAtOffset(x - 10, y);
                        cs.showText("Texto");
                        cs.endText();
                    } else if (i == 1) {
                        BufferedImage imagem = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
                        var pdfImg = org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc, imagem);
                        cs.drawImage(pdfImg, x - 5, y - 5, 10, 10);
                    } else if (i == 2) {
                        cs.addRect(x - 3, y - 3, 6, 6);
                        cs.fill();
                    } else {
                        cs.addRect(20, 20, 10, 10); // conteúdo longe do selo, não é alerta
                        cs.fill();
                    }
                }
            }
            doc.save(original.toFile());
        }
        byte[] antes = Files.readAllBytes(original);
        assertEquals(List.of(1, 2, 3), gerador.paginasSobrepostas(original, cfg, CONTEUDO));
        assertArrayEquals(antes, Files.readAllBytes(original));
    }

    @Test
    void preservaOOriginalEAplicaEmTodasAsPaginas() throws Exception {
        Path original = Pdfs.criar(pasta.resolve("o.pdf"), 3, "Original");
        Path saida = pasta.resolve("s.pdf");
        gerador.selar(original, saida, ConfiguracaoDoSelo.PADRAO, CONTEUDO);

        byte[] a = Files.readAllBytes(original);
        byte[] b = Files.readAllBytes(saida);
        assertArrayEquals(a, Arrays.copyOf(b, a.length), "gravação incremental: o original fica intacto no início");
        try (PDDocument doc = Loader.loadPDF(saida.toFile())) {
            assertEquals(3, doc.getNumberOfPages());
            for (int i = 0; i < 3; i++) {
                assertEquals(1, doc.getPage(i).getAnnotations().size());
                assertTrue(doc.getPage(i).getAnnotations().getFirst().getContents().contains("PL 012/2026"));
            }
        }
    }

    @Test
    @DisplayNameCelulas
    void celulaPadraoFicaNoTopoADireita() throws Exception {
        Path saida = selar(Pdfs.criar(pasta.resolve("o.pdf"), 1, "x"), ConfiguracaoDoSelo.PADRAO);
        BufferedImage img = renderizar(saida, 0);
        // A4 renderizada a 72 dpi: 595 x 842. Selo 75 x 15 mm a 10 mm das bordas.
        assertTrue(temSelo(img, 340, 20, 565, 70), "esperado no topo à direita");
        assertTrue(!temSelo(img, 20, 700, 300, 830), "nada na base à esquerda");
    }

    @Test
    void ajustePorPaginaERotacao() throws Exception {
        ConfiguracaoDoSelo cfg = ConfiguracaoDoSelo.PADRAO.comAjuste(2, new PosicaoDoSelo(4, 90, 100));
        Path saida = selar(Pdfs.criar(pasta.resolve("o.pdf"), 2, "x"), cfg);
        assertTrue(temSelo(renderizar(saida, 0), 340, 20, 565, 70));
        BufferedImage p2 = renderizar(saida, 1);
        // Em pé, na lateral esquerda, centralizado na altura: 15 x 75 mm.
        assertTrue(temSelo(p2, 25, 300, 75, 540), "esperado em pé no meio da lateral esquerda");
        assertTrue(!temSelo(p2, 340, 20, 565, 70), "sem selo no topo à direita da página 2");
    }

    @Test
    @DisplayNameCelulas
    void respeitaRotacaoEAreaVisivelDaPagina() throws Exception {
        Path saida = selar(Pdfs.misto(pasta.resolve("misto.pdf")), ConfiguracaoDoSelo.PADRAO);
        // Página 2 girada 90°: vista deitada (842 x 595); o selo continua no topo à direita da vista.
        BufferedImage p2 = renderizar(saida, 1);
        assertEquals(842, p2.getWidth(), 1);
        assertTrue(temSelo(p2, 590, 20, 815, 70), "topo à direita da página girada");
        // Página 3: CropBox 600 x 450 deslocada; o selo fica dentro da área visível.
        BufferedImage p3 = renderizar(saida, 2);
        assertEquals(600, p3.getWidth(), 1);
        assertTrue(temSelo(p3, 345, 20, 575, 70), "topo à direita da área visível");
    }

    @Test
    void posicaoLivreArrastada() throws Exception {
        // 100 mm da esquerda e 150 mm do topo: canto em (283, 425) pt na imagem de 72 dpi; selo 75 x 15 mm.
        ConfiguracaoDoSelo cfg = ConfiguracaoDoSelo.PADRAO.comPadrao(PosicaoDoSelo.livre(100, 150, 0, 100));
        Path saida = selar(Pdfs.criar(pasta.resolve("o.pdf"), 1, "x"), cfg);
        BufferedImage img = renderizar(saida, 0);
        assertTrue(temSelo(img, 290, 430, 490, 460), "esperado onde foi solto");
        assertTrue(!temSelo(img, 340, 20, 565, 70), "nada no topo à direita");
        try (PDDocument doc = Loader.loadPDF(saida.toFile())) {
            var r = doc.getPage(0).getAnnotations().getFirst().getRectangle();
            assertEquals(100 * GeradorDeSeloPdfBox.MM, r.getLowerLeftX(), 0.5);
            assertEquals(842 - 150 * GeradorDeSeloPdfBox.MM, r.getUpperRightY(), 0.5);
            assertEquals(75 * GeradorDeSeloPdfBox.MM, r.getWidth(), 0.5);
        }
    }

    @Test
    void posicaoLivreEmPaginaGiradaUsaAVistaDaTela() throws Exception {
        // Página 2 do misto: vista deitada 842 x 595. Encostado no canto inferior direito da vista.
        double larguraMm = 842 / GeradorDeSeloPdfBox.MM, alturaMm = 595 / GeradorDeSeloPdfBox.MM;
        ConfiguracaoDoSelo cfg = ConfiguracaoDoSelo.PADRAO.comAjuste(2,
                PosicaoDoSelo.livre(Math.floor(larguraMm - 75), Math.floor(alturaMm - 15), 0, 100));
        Path saida = selar(Pdfs.misto(pasta.resolve("misto.pdf")), cfg);
        BufferedImage p2 = renderizar(saida, 1);
        assertTrue(temSelo(p2, 640, 560, 835, 590), "canto inferior direito da página girada");
    }

    @Test
    void recusaPosicaoLivreForaDaPagina() {
        Path o = Pdfs.criar(pasta.resolve("o.pdf"), 2, "x");
        // A4 tem 210 mm de largura: a 150 mm da esquerda, um selo de 75 mm sai da página.
        ConfiguracaoDoSelo fora = ConfiguracaoDoSelo.PADRAO.comAjuste(2, PosicaoDoSelo.livre(150, 20, 0, 100));
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> gerador.selar(o, pasta.resolve("s.pdf"), fora, CONTEUDO));
        assertTrue(e.getMessage().contains("não cabe inteiro na página 2"), e.getMessage());
        ConfiguracaoDoSelo embaixo = ConfiguracaoDoSelo.PADRAO.comPadrao(PosicaoDoSelo.livre(10, 290, 0, 100));
        assertThrows(ErroDeDominio.class, () -> gerador.selar(o, pasta.resolve("s.pdf"), embaixo, CONTEUDO));
    }

    @Test
    void textoGiradoPermaneceLegivel() throws Exception {
        ConfiguracaoDoSelo cfg = ConfiguracaoDoSelo.PADRAO.comPadrao(new PosicaoDoSelo(6, 90, 100));
        Path saida = selar(Pdfs.criar(pasta.resolve("o.pdf"), 1, "x"), cfg);
        try (PDDocument doc = Loader.loadPDF(saida.toFile())) {
            var ap = doc.getPage(0).getAnnotations().getFirst().getNormalAppearanceStream();
            assertEquals(0, ap.getMatrix().getScaleX(), 1e-6);
            assertEquals(1, ap.getMatrix().getShearY(), 1e-6);
        }
    }

    @ParameterizedTest
    @EnumSource(ModeloDeSelo.class)
    void todosOsModelos(ModeloDeSelo modelo) throws Exception {
        Path saida = selar(Pdfs.criar(pasta.resolve("o.pdf"), 1, "x"), ConfiguracaoDoSelo.PADRAO.comModelo(modelo));
        assertTrue(temSelo(renderizar(saida, 0), 340, 20, 565, 70));
    }

    @Test
    void recusaSeloQueNaoCabe() {
        Path o = Pdfs.misto(pasta.resolve("o.pdf"));
        // Página 3: área visível de 600 x 450 pt (cerca de 212 x 159 mm); em pé a 200% o selo tem 150 mm.
        ConfiguracaoDoSelo enorme = ConfiguracaoDoSelo.PADRAO.comAjuste(3, new PosicaoDoSelo(6, 90, 200));
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> gerador.selar(o, pasta.resolve("s.pdf"), enorme, CONTEUDO));
        assertTrue(e.getMessage().contains("não cabe na página 3"), e.getMessage());
        ConfiguracaoDoSelo paginaInexistente = ConfiguracaoDoSelo.PADRAO.comAjuste(5, PosicaoDoSelo.ler("1"));
        assertThrows(ErroDeDominio.class, () -> gerador.selar(o, pasta.resolve("s.pdf"), paginaInexistente, CONTEUDO));
    }

    @Test
    void selaPdfAssinadoSemTocarNosBytesAssinados() throws Exception {
        Path o = Pdfs.assinadoDeVerdade(pasta.resolve("a.pdf"), "assinado", null, null);
        Path s = pasta.resolve("s.pdf");
        gerador.selar(o, s, ConfiguracaoDoSelo.PADRAO, CONTEUDO);
        byte[] original = java.nio.file.Files.readAllBytes(o);
        assertArrayEquals(original, java.util.Arrays.copyOf(java.nio.file.Files.readAllBytes(s), original.length));
    }

    @Test
    void naoSelaPdfProtegido() {
        Path o = Pdfs.protegido(pasta.resolve("p.pdf"), "protegido", "");
        assertThrows(IllegalStateException.class,
                () -> gerador.selar(o, pasta.resolve("s.pdf"), ConfiguracaoDoSelo.PADRAO, CONTEUDO));
    }

    @Test
    void comprovante() throws Exception {
        Path saida = pasta.resolve("c.pdf");
        String hash = "ab".repeat(32);
        gerador.comprovante(saida, new DadosDoComprovante(List.of("Câmara Municipal de Exemplo",
                "Secretaria Legislativa", "Exemplo/PI - CNPJ 11.222.333/0001-81"), "045/2026", "PL 012/2026", "Projeto de Lei",
                "15/12/2026 10:15", "Dispõe sobre a denominação da praça central e dá outras providências.",
                List.of("Vereadora Ana Lima", "Vereador Bruno Costa"), "projeto assinado.pdf", hash, 3, 2, "a assinatura certifica o documento sem permitir anotações (DocMDP P2)"), false);
        try (PDDocument doc = Loader.loadPDF(saida.toFile())) {
            assertEquals(1, doc.getNumberOfPages());
            String texto = new PDFTextStripper().getText(doc).replaceAll("\\s+", "");
            assertTrue(texto.contains("COMPROVANTEDEPROTOCOLO"));
            assertTrue(texto.contains("045/2026"));
            assertTrue(texto.contains(hash), "o hash completo aparece, mesmo quebrado em linhas");
            assertTrue(texto.contains("VereadoraAnaLima;VereadorBrunoCosta"));
            assertTrue(texto.startsWith("CâmaraMunicipaldeExemploSecretariaLegislativaExemplo/PI-CNPJ11.222.333/0001-81"
                    + "COMPROVANTEDEPROTOCOLO"), texto);
        }
    }

    @Test
    void seloInstitucionalComCabecalhoCresceEMostraOsDados() throws Exception {
        Path o = Pdfs.criar(pasta.resolve("o.pdf"), 1, "texto");
        ConteudoDoSelo c = new ConteudoDoSelo(List.of("Câmara Municipal de Exemplo", "Secretaria Legislativa"),
                "045/2026", "PL 012/2026", "15/12/2026 10:15");
        Path saida = pasta.resolve("cab.pdf");
        gerador.selar(o, saida, ConfiguracaoDoSelo.PADRAO, c);
        try (PDDocument doc = Loader.loadPDF(saida.toFile())) {
            var selo = doc.getPage(0).getAnnotations().getLast();
            assertEquals("Câmara Municipal de Exemplo | Secretaria Legislativa | PROTOCOLO GERAL Nº 045/2026 | "
                    + "PL 012/2026 | 15/12/2026 10:15", selo.getContents());
            assertEquals(21 * GeradorDeSeloPdfBox.MM, selo.getRectangle().getHeight(), 0.01);
            assertEquals(75 * GeradorDeSeloPdfBox.MM, selo.getRectangle().getWidth(), 0.01);
        }
        // o Compacto em linha continua só com os essenciais
        Path compacto = pasta.resolve("compacto.pdf");
        gerador.selar(o, compacto, ConfiguracaoDoSelo.PADRAO.comModelo(ModeloDeSelo.COMPACTO_EM_LINHA), c);
        try (PDDocument doc = Loader.loadPDF(compacto.toFile())) {
            var selo = doc.getPage(0).getAnnotations().getLast();
            assertEquals("Protocolo 045/2026 · PL 012/2026 · 15/12/2026 10:15", selo.getContents());
            assertEquals(7 * GeradorDeSeloPdfBox.MM, selo.getRectangle().getHeight(), 0.01);
        }
    }

    static ConteudoDoSelo comLogo(LogoDoSelo logo) {
        return new ConteudoDoSelo(List.of("Câmara Municipal de Exemplo"), "045/2026", "PL 012/2026", "15/12/2026 10:15", logo);
    }

    static final LogoDoSelo LOGO = new LogoDoSelo(Pdfs.LOGO_FICTICIA, LogoDoSelo.Cor.CINZA_CLARO, LogoDoSelo.Lado.ESQUERDA, 100);

    @Test
    void logoNoSeloInstitucionalSemTocarNoOriginal() throws Exception {
        Path o = Pdfs.criar(pasta.resolve("o.pdf"), 2, "texto");
        Path s = pasta.resolve("logo.pdf");
        gerador.selar(o, s, ConfiguracaoDoSelo.PADRAO, comLogo(LOGO));
        byte[] a = Files.readAllBytes(o);
        assertArrayEquals(a, Arrays.copyOf(Files.readAllBytes(s), a.length), "gravação incremental");
        try (PDDocument doc = Loader.loadPDF(s.toFile())) {
            var selo = doc.getPage(1).getAnnotations().getLast();
            assertEquals("Câmara Municipal de Exemplo | PROTOCOLO GERAL Nº 045/2026 | PL 012/2026 | 15/12/2026 10:15",
                    selo.getContents(), "a logo não muda o texto do selo");
        }
        int[] esqDir = cinzaNasMetades(s);
        assertTrue(esqDir[0] > 50, "logo cinza à esquerda: " + esqDir[0]);
        assertEquals(0, esqDir[1], "nada cinza à direita");

        Path direita = pasta.resolve("direita.pdf");
        gerador.selar(o, direita, ConfiguracaoDoSelo.PADRAO, comLogo(LOGO.com(LogoDoSelo.Cor.CINZA_CLARO, LogoDoSelo.Lado.DIREITA, 100)));
        esqDir = cinzaNasMetades(direita);
        assertEquals(0, esqDir[0]);
        assertTrue(esqDir[1] > 50);

        Path menor = pasta.resolve("menor.pdf");
        gerador.selar(o, menor, ConfiguracaoDoSelo.PADRAO, comLogo(LOGO.com(LogoDoSelo.Cor.CINZA_CLARO, LogoDoSelo.Lado.ESQUERDA, 50)));
        int pequena = cinzaNasMetades(menor)[0];
        assertTrue(pequena > 10 && pequena < cinzaNasMetades(s)[0] / 2, "a 50% a logo ocupa bem menos: " + pequena);
    }

    @Test
    void logoNaCorDoSeloENoMinimalista() throws Exception {
        Path o = Pdfs.criar(pasta.resolve("o.pdf"), 1, "texto");
        Path azul = pasta.resolve("azul.pdf");
        gerador.selar(o, azul, ConfiguracaoDoSelo.PADRAO, comLogo(LOGO.com(LogoDoSelo.Cor.COR_DO_SELO, LogoDoSelo.Lado.ESQUERDA, 100)));
        assertEquals(0, cinzaNasMetades(azul)[0], "na cor do selo não há cinza");
        Path minimalista = pasta.resolve("mini.pdf");
        gerador.selar(o, minimalista, ConfiguracaoDoSelo.PADRAO.comModelo(ModeloDeSelo.MINIMALISTA), comLogo(LOGO));
        assertTrue(cinzaNasMetades(minimalista)[0] > 50);
    }

    static Path paginaVermelha(Path arquivo) throws Exception {
        try (PDDocument doc = new PDDocument()) {
            var pagina = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4);
            doc.addPage(pagina);
            try (var cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, pagina)) {
                cs.setNonStrokingColor(1f, 0f, 0f);
                cs.addRect(0, 0, pagina.getMediaBox().getWidth(), pagina.getMediaBox().getHeight());
                cs.fill();
            }
            doc.save(arquivo.toFile());
        }
        return arquivo;
    }

    @ParameterizedTest
    @EnumSource(ModeloDeSelo.class)
    void fundoBrancoEscondeOConteudoEmbaixoDoSelo(ModeloDeSelo modelo) throws Exception {
        Path s = pasta.resolve("fundo.pdf");
        gerador.selar(paginaVermelha(pasta.resolve("vermelha.pdf")), s, ConfiguracaoDoSelo.PADRAO.comModelo(modelo), CONTEUDO);
        try (PDDocument doc = Loader.loadPDF(s.toFile())) {
            var r = doc.getPage(0).getAnnotations().getLast().getRectangle();
            BufferedImage img = new PDFRenderer(doc).renderImage(0, 2);
            float h = doc.getPage(0).getMediaBox().getHeight();
            // perto da borda direita, por dentro, onde não há texto nem moldura
            int x = (int) ((r.getUpperRightX() - 2.5f) * 2);
            int y = (int) ((h - r.getLowerLeftY() - r.getHeight() / 2) * 2);
            assertEquals(0xffffff, img.getRGB(x, y) & 0xffffff, modelo + ": fundo branco");
            // fora do selo, a página continua vermelha
            assertEquals(0xff0000, img.getRGB(x + 20, y) & 0xffffff);
        }
    }

    @Test
    void partesSemitransparentesDaLogoDeixamVerOQueEstaEmbaixoDelas() throws Exception {
        Path vermelha = paginaVermelha(pasta.resolve("vermelha.pdf"));
        String preto = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\">"
                + "<rect width=\"10\" height=\"10\" fill=\"#000\"/>%s</svg>";
        int[] opaca = corNoMeioDaLogo(vermelha, String.format(preto, ""));
        // opaca: o cinza claro (158) cobre tudo
        assertTrue(Math.abs(opaca[0] - opaca[1]) < 6 && Math.abs(opaca[0] - 158) < 6, Arrays.toString(opaca));
        // branco a 50% sobre o preto da própria logo: metade do cinza aparece (≈ 206); se a
        // opacidade virasse tom mais claro, o branco cobriria tudo (255)
        int[] meia = corNoMeioDaLogo(vermelha, String.format(preto, "<rect width=\"10\" height=\"10\" fill=\"#fff\" fill-opacity=\"0.5\"/>"));
        assertEquals(206, meia[0], 6, Arrays.toString(meia));
        assertEquals(206, meia[1], 6, Arrays.toString(meia));
        // sem nada embaixo da logo, só o fundo branco do selo: o vermelho da página não aparece
        int[] soMeia = corNoMeioDaLogo(vermelha, "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\">"
                + "<rect width=\"10\" height=\"10\" fill=\"#000\" fill-opacity=\"0.5\"/></svg>");
        assertEquals(206, soMeia[0], 6, Arrays.toString(soMeia));
        assertEquals(206, soMeia[1], 6, Arrays.toString(soMeia));
    }

    @Test
    void desenhoDaLogoSegueASintaxeDoPdf() throws Exception {
        Path s = pasta.resolve("sintaxe.pdf");
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\">"
                + "<rect width=\"10\" height=\"10\" fill=\"#333\" fill-opacity=\".5\" stroke=\"#000\"/>"
                + "<circle cx=\"5\" cy=\"5\" r=\"3\" fill=\"#fff\"/></svg>";
        gerador.selar(Pdfs.criar(pasta.resolve("o.pdf"), 1, "x"), s, ConfiguracaoDoSelo.PADRAO,
                comLogo(new LogoDoSelo(svg, LogoDoSelo.Cor.COR_DO_SELO, LogoDoSelo.Lado.ESQUERDA, 100)));
        try (PDDocument doc = Loader.loadPDF(s.toFile())) {
            var ap = doc.getPage(0).getAnnotations().getLast().getNormalAppearanceStream();
            var parser = new org.apache.pdfbox.pdfparser.PDFStreamParser(ap);
            java.util.Set<String> construcao = java.util.Set.of("m", "l", "c", "v", "y", "h", "re");
            java.util.Set<String> pintura = java.util.Set.of("f", "F", "f*", "S", "s", "B", "B*", "b", "b*", "n");
            boolean dentroDoCaminho = false;
            int transparencias = 0;
            for (Object t = parser.parseNextToken(); t != null; t = parser.parseNextToken()) {
                if (t instanceof org.apache.pdfbox.contentstream.operator.Operator op) {
                    String n = op.getName();
                    if (construcao.contains(n)) {
                        dentroDoCaminho = true;
                    } else if (pintura.contains(n)) {
                        dentroDoCaminho = false;
                    } else if (!n.equals("W") && !n.equals("W*")) {
                        assertFalse(dentroDoCaminho, "operador " + n + " no meio de um caminho");
                        transparencias += n.equals("gs") ? 1 : 0;
                    }
                }
            }
            assertEquals(1, transparencias, "só a forma semitransparente muda a transparência");
        }
    }

    int[] corNoMeioDaLogo(Path pdf, String svg) throws Exception {
        Path s = pasta.resolve("t-" + System.nanoTime() + ".pdf");
        gerador.selar(pdf, s, ConfiguracaoDoSelo.PADRAO,
                comLogo(new LogoDoSelo(svg, LogoDoSelo.Cor.CINZA_CLARO, LogoDoSelo.Lado.ESQUERDA, 100)));
        try (PDDocument doc = Loader.loadPDF(s.toFile())) {
            var r = doc.getPage(0).getAnnotations().getLast().getRectangle();
            BufferedImage img = new PDFRenderer(doc).renderImage(0, 2);
            float h = doc.getPage(0).getMediaBox().getHeight();
            // logo quadrada à esquerda: começa 5 pt depois da borda e tem a altura útil do selo
            float lado = r.getHeight() - 2 * 1.5f * GeradorDeSeloPdfBox.MM;
            int x = (int) ((r.getLowerLeftX() + 5 + lado / 2) * 2);
            int y = (int) ((h - r.getLowerLeftY() - r.getHeight() / 2) * 2);
            int rgb = img.getRGB(x, y);
            return new int[] {(rgb >> 16) & 0xff, (rgb >> 8) & 0xff, rgb & 0xff};
        }
    }

    @Test
    void compactoNaoMostraLogo() throws Exception {
        Path o = Pdfs.criar(pasta.resolve("o.pdf"), 1, "texto");
        Path s = pasta.resolve("compacto.pdf");
        gerador.selar(o, s, ConfiguracaoDoSelo.PADRAO.comModelo(ModeloDeSelo.COMPACTO_EM_LINHA), comLogo(LOGO));
        int[] c = cinzaNasMetades(s);
        assertEquals(0, c[0] + c[1]);
        assertFalse(LogoDoSelo.cabeNo(ModeloDeSelo.COMPACTO_EM_LINHA));
    }

    static int[] cinzaNasMetades(Path pdf) throws Exception {
        return Pdfs.cinzaNasMetades(pdf);
    }

    Path selar(Path original, ConfiguracaoDoSelo cfg) {
        Path saida = pasta.resolve("selado-" + System.nanoTime() + ".pdf");
        gerador.selar(original, saida, cfg, CONTEUDO);
        return saida;
    }

    static BufferedImage renderizar(Path pdf, int pagina) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            return new PDFRenderer(doc).renderImage(pagina, 1f);
        }
    }

    /** Há pixels azuis do selo no retângulo (coordenadas da imagem, origem no topo)? */
    static boolean temSelo(BufferedImage img, int x0, int y0, int x1, int y1) {
        int achados = 0;
        for (int x = x0; x < Math.min(x1, img.getWidth()); x++) {
            for (int y = y0; y < Math.min(y1, img.getHeight()); y++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xff, g = (rgb >> 8) & 0xff, b = rgb & 0xff;
                if (b > 90 && b > r + 40 && b > g + 20) {
                    achados++;
                }
            }
        }
        return achados > 20;
    }

    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @org.junit.jupiter.api.DisplayName("posição na grade")
    @interface DisplayNameCelulas {}
}
