package gestormaterias.dominio.selo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.DesenhoVetorial.Forma;
import gestormaterias.dominio.selo.DesenhoVetorial.Segmento;
import gestormaterias.dominio.selo.DesenhoVetorial.TipoDeSegmento;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LeitorDeSvgTest {
    static final String NS = "xmlns=\"http://www.w3.org/2000/svg\"";

    static String svg(String corpo) {
        return "<svg " + NS + " viewBox=\"0 0 100 50\">" + corpo + "</svg>";
    }

    static Forma unica(String corpo) {
        DesenhoVetorial d = LeitorDeSvg.ler(svg(corpo));
        assertEquals(1, d.formas().size());
        return d.formas().getFirst();
    }

    static double[] ultimoPonto(Forma f) {
        for (int i = f.segmentos().size() - 1; i >= 0; i--) {
            double[] p = f.segmentos().get(i).pontos();
            if (p.length > 0) {
                return new double[] {p[p.length - 2], p[p.length - 1]};
            }
        }
        throw new AssertionError("sem pontos");
    }

    @Test
    void areaVisivelPeloViewBoxOuPelaLarguraEAltura() {
        DesenhoVetorial d = LeitorDeSvg.ler("<svg " + NS + " viewBox=\"-5 10 200 100\"><rect width=\"1\" height=\"1\"/></svg>");
        assertEquals(-5, d.x());
        assertEquals(10, d.y());
        assertEquals(2.0, d.proporcao(), 1e-9);
        DesenhoVetorial semViewBox = LeitorDeSvg.ler("<svg " + NS + " width=\"40mm\" height=\"20mm\"><rect width=\"1\" height=\"1\"/></svg>");
        assertEquals(40, semViewBox.largura());
        assertEquals(20, semViewBox.altura());
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler("<svg " + NS + " width=\"100%\" height=\"50%\"><rect width=\"1\" height=\"1\"/></svg>"));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler("<svg " + NS + "><rect width=\"1\" height=\"1\"/></svg>"));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler("<svg " + NS + " viewBox=\"0 0 0 10\"><rect width=\"1\" height=\"1\"/></svg>"));
    }

    @Test
    void retanguloViraCaminhoFechadoComPreenchimentoPretoPorPadrao() {
        Forma f = unica("<rect x=\"5\" y=\"6\" width=\"10\" height=\"20\"/>");
        assertEquals(0.0, f.preenchimento());
        assertNull(f.contorno());
        assertEquals(TipoDeSegmento.MOVER, f.segmentos().getFirst().tipo());
        assertArrayEquals(new double[] {5, 6}, f.segmentos().getFirst().pontos(), 1e-9);
        assertEquals(TipoDeSegmento.FECHAR, f.segmentos().getLast().tipo());
        assertTrue(f.segmentos().stream().anyMatch(s -> s.tipo() == TipoDeSegmento.LINHA
                && Math.abs(s.pontos()[0] - 15) < 1e-9 && Math.abs(s.pontos()[1] - 26) < 1e-9));
    }

    @Test
    void retanguloArredondadoCirculoEElipseUsamCurvas() {
        for (String corpo : List.of("<rect width=\"10\" height=\"10\" rx=\"2\"/>", "<circle cx=\"50\" cy=\"25\" r=\"10\"/>",
                "<ellipse cx=\"50\" cy=\"25\" rx=\"20\" ry=\"10\"/>")) {
            Forma f = unica(corpo);
            assertTrue(f.segmentos().stream().anyMatch(s -> s.tipo() == TipoDeSegmento.CURVA), corpo);
        }
        // círculo e elipse de raio zero não desenham nada
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<circle cx=\"5\" cy=\"5\" r=\"0\"/>")));
    }

    @Test
    void linhaPolilinhaEPoligono() {
        Forma linha = unica("<line x1=\"0\" y1=\"0\" x2=\"10\" y2=\"5\" stroke=\"black\"/>");
        assertNull(linha.preenchimento(), "linha não tem preenchimento");
        assertEquals(0.0, linha.contorno());
        Forma poligono = unica("<polygon points=\"0,0 10,0 10,10\"/>");
        assertEquals(TipoDeSegmento.FECHAR, poligono.segmentos().getLast().tipo());
        Forma polilinha = unica("<polyline points=\"0 0 10 0 10 10\" fill=\"none\" stroke=\"#000\"/>");
        assertNotEquals(TipoDeSegmento.FECHAR, polilinha.segmentos().getLast().tipo());
    }

    @Test
    void caminhoComComandosRelativosEAbsolutos() {
        Forma f = unica("<path d=\"m10 10 h10 v10 h-10 z M50,5 L60,5 V15 H50 Z\"/>");
        List<Segmento> s = f.segmentos();
        assertArrayEquals(new double[] {10, 10}, s.get(0).pontos(), 1e-9);
        assertArrayEquals(new double[] {20, 10}, s.get(1).pontos(), 1e-9);
        assertArrayEquals(new double[] {20, 20}, s.get(2).pontos(), 1e-9);
        assertArrayEquals(new double[] {10, 20}, s.get(3).pontos(), 1e-9);
        assertEquals(TipoDeSegmento.FECHAR, s.get(4).tipo());
        assertArrayEquals(new double[] {50, 5}, s.get(5).pontos(), 1e-9);
        assertArrayEquals(new double[] {50, 15}, s.get(8).pontos(), 1e-9);
    }

    @Test
    void numerosCompactadosComoOsEditoresGravam() {
        // "M1.5.5" = (1.5, 0.5); "-1-1" = (-1, -1); expoente
        Forma f = unica("<path d=\"M1.5.5l1e1-1-1-1z\"/>");
        assertArrayEquals(new double[] {1.5, 0.5}, f.segmentos().get(0).pontos(), 1e-9);
        assertArrayEquals(new double[] {11.5, -0.5}, f.segmentos().get(1).pontos(), 1e-9);
        assertArrayEquals(new double[] {10.5, -1.5}, f.segmentos().get(2).pontos(), 1e-9);
    }

    @Test
    void curvasSuavesEQuadraticasTerminamNoPontoCerto() {
        assertArrayEquals(new double[] {40, 10}, ultimoPonto(unica("<path d=\"M0 10 C5 0 15 0 20 10 S35 20 40 10\"/>")), 1e-9);
        assertArrayEquals(new double[] {40, 10}, ultimoPonto(unica("<path d=\"M0 10 Q10 0 20 10 T40 10\"/>")), 1e-9);
        assertArrayEquals(new double[] {40, 10}, ultimoPonto(unica("<path d=\"M0 10 q10 -10 20 0 t20 0\"/>")), 1e-9);
        Forma q = unica("<path d=\"M0 0 Q30 30 60 0\"/>");
        // quadrática vira cúbica: pontos de controle a 2/3 do caminho até o controle
        assertArrayEquals(new double[] {20, 20, 40, 20, 60, 0}, q.segmentos().get(1).pontos(), 1e-9);
    }

    @Test
    void arcoViraCurvasQuePassamPeloRaio() {
        Forma f = unica("<path d=\"M10 25 A15 15 0 0 1 40 25\"/>");
        assertArrayEquals(new double[] {40, 25}, ultimoPonto(f), 1e-9);
        // meio-círculo de raio 15 centrado em (25,25): todos os pontos finais ficam a 15 do centro
        for (Segmento s : f.segmentos()) {
            if (s.tipo() == TipoDeSegmento.CURVA) {
                double[] p = s.pontos();
                assertEquals(15, Math.hypot(p[4] - 25, p[5] - 25), 1e-6);
            }
        }
        // raio pequeno demais é aumentado (regra do SVG) e arco de raio zero vira reta
        assertArrayEquals(new double[] {40, 25}, ultimoPonto(unica("<path d=\"M10 25 A1 1 0 0 0 40 25\"/>")), 1e-9);
        Forma reta = unica("<path d=\"M10 25 A0 0 0 0 0 40 25\"/>");
        assertEquals(TipoDeSegmento.LINHA, reta.segmentos().get(1).tipo());
        // bandeiras compactadas: "a5 5 0 1010 0"
        assertArrayEquals(new double[] {20, 25}, ultimoPonto(unica("<path d=\"M10 25a5 5 0 1010 0\"/>")), 1e-9);
    }

    @Test
    void transformacoesDoGrupoEDoElemento() {
        Forma f = unica("<g transform=\"translate(10 5) scale(2)\"><rect width=\"1\" height=\"1\" transform=\"rotate(90)\"/></g>");
        // rotate(90) leva (1,0) a (0,1); scale 2 → (0,2); translate → (10,7)
        assertTrue(f.segmentos().stream().anyMatch(s -> s.pontos().length == 2
                && Math.abs(s.pontos()[0] - 10) < 1e-9 && Math.abs(s.pontos()[1] - 7) < 1e-9));
        Forma centro = unica("<rect x=\"10\" y=\"10\" width=\"2\" height=\"2\" transform=\"rotate(180 11 11)\"/>");
        assertArrayEquals(new double[] {12, 12}, centro.segmentos().getFirst().pontos(), 1e-9);
        Forma matriz = unica("<rect width=\"1\" height=\"1\" transform=\"matrix(1,0,0,1,30,40)\"/>");
        assertArrayEquals(new double[] {30, 40}, matriz.segmentos().getFirst().pontos(), 1e-9);
        Forma cisalhada = unica("<rect x=\"0\" y=\"10\" width=\"1\" height=\"1\" transform=\"skewX(45)\"/>");
        assertArrayEquals(new double[] {10, 10}, cisalhada.segmentos().getFirst().pontos(), 1e-9);
        // a largura do contorno acompanha a escala
        assertEquals(6, unica("<line x2=\"1\" stroke=\"#000\" stroke-width=\"2\" transform=\"scale(3)\"/>").larguraDoContorno(), 1e-9);
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<rect width=\"1\" height=\"1\" transform=\"perspective(2)\"/>")));
    }

    @Test
    void coresViramLuminosidade() {
        assertEquals(0.2126, unica("<rect width=\"1\" height=\"1\" fill=\"#f00\"/>").preenchimento(), 1e-4);
        assertEquals(0.2126, unica("<rect width=\"1\" height=\"1\" fill=\"red\"/>").preenchimento(), 1e-4);
        assertEquals(0.7152, unica("<rect width=\"1\" height=\"1\" fill=\"rgb(0, 255, 0)\"/>").preenchimento(), 1e-4);
        assertEquals(1.0, unica("<rect width=\"1\" height=\"1\" style=\"fill:#FFFFFF\"/>").preenchimento(), 1e-9);
        assertEquals(0.0, unica("<rect width=\"1\" height=\"1\" fill=\"currentColor\"/>").preenchimento(), 1e-9);
        // a opacidade fica separada da cor (transparência real no PDF), multiplicada pela dos grupos
        Forma meia = unica("<rect width=\"1\" height=\"1\" fill-opacity=\"0.5\"/>");
        assertEquals(0.0, meia.preenchimento(), 1e-9);
        assertEquals(0.5, meia.opacidadeDoPreenchimento(), 1e-9);
        Forma grupo = unica("<g opacity=\"0.5\"><rect width=\"1\" height=\"1\" fill-opacity=\"50%\" stroke=\"#000\" stroke-opacity=\".8\"/></g>");
        assertEquals(0.25, grupo.opacidadeDoPreenchimento(), 1e-9);
        assertEquals(0.4, grupo.opacidadeDoContorno(), 1e-9);
        assertEquals(1.0, unica("<rect width=\"1\" height=\"1\"/>").opacidadeDoPreenchimento(), 1e-9);
        // totalmente transparente não desenha
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<rect width=\"1\" height=\"1\" opacity=\"0\"/>")));
        assertNull(unica("<rect width=\"1\" height=\"1\" fill-opacity=\"0\" stroke=\"#000\"/>").preenchimento());
        // herança: o grupo define, o filho herda; o style vence o atributo
        Forma herdada = unica("<g fill=\"none\" stroke=\"#000\"><rect width=\"1\" height=\"1\"/></g>");
        assertNull(herdada.preenchimento());
        assertEquals(0.0, herdada.contorno());
        assertEquals(1.0, unica("<rect width=\"1\" height=\"1\" fill=\"#000\" style=\"fill: white\"/>").preenchimento(), 1e-9);
        assertTrue(unica("<rect width=\"1\" height=\"1\" fill-rule=\"evenodd\"/>").parImpar());
        assertFalse(unica("<rect width=\"1\" height=\"1\"/>").parImpar());
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<rect width=\"1\" height=\"1\" fill=\"url(#grad)\"/>")));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<rect width=\"1\" height=\"1\" fill=\"#12\"/>")));
    }

    @Test
    void ignoraOQueNaoAparece() {
        DesenhoVetorial d = LeitorDeSvg.ler(svg("<title>Logo</title><desc>x</desc><metadata><x/></metadata>"
                + "<defs><linearGradient id=\"g\"/></defs><rect width=\"1\" height=\"1\" display=\"none\"/>"
                + "<g visibility=\"hidden\"><rect width=\"1\" height=\"1\"/></g><rect width=\"1\" height=\"1\" fill=\"none\"/>"
                + "<circle r=\"5\" cx=\"5\" cy=\"5\"/>"));
        assertEquals(1, d.formas().size());
        // elementos de outros espaços de nomes (Inkscape, Illustrator) são ignorados
        String inkscape = "<svg " + NS + " xmlns:sodipodi=\"http://sodipodi.sourceforge.net/DTD/sodipodi-0.dtd\" viewBox=\"0 0 10 10\">"
                + "<sodipodi:namedview id=\"n\"/><rect width=\"1\" height=\"1\"/></svg>";
        assertEquals(1, LeitorDeSvg.ler(inkscape).formas().size());
        ErroDeDominio vazia = assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<rect width=\"1\" height=\"1\" fill=\"none\"/>")));
        assertTrue(vazia.getMessage().contains("nenhuma forma visível"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "<script>alert(1)</script>",
        "<rect width=\"1\" height=\"1\" onclick=\"alert(1)\"/>",
        "<use href=\"#a\"/>",
        "<image href=\"foto.png\" width=\"1\" height=\"1\"/>",
        "<foreignObject><p xmlns=\"http://www.w3.org/1999/xhtml\">x</p></foreignObject>",
        "<style>rect{fill:red}</style>",
        "<text x=\"0\" y=\"10\">Câmara</text>",
        "<a href=\"https://exemplo.invalid\"><rect width=\"1\" height=\"1\"/></a>",
        "<rect width=\"1\" height=\"1\"><animate attributeName=\"x\" to=\"5\"/></rect>",
        "<rect width=\"1\" height=\"1\" filter=\"url(#f)\"/>",
        "<rect width=\"1\" height=\"1\" style=\"clip-path:url(#c)\"/>",
        "<g mask=\"url(#m)\"><rect width=\"1\" height=\"1\"/></g>",
        "<svg viewBox=\"0 0 1 1\"><rect width=\"1\" height=\"1\"/></svg>",
        "<defs><script>alert(1)</script></defs><rect width=\"1\" height=\"1\"/>",
        "<blink/><rect width=\"1\" height=\"1\"/>",
        "<path d=\"L10 10\"/>",
        "<path d=\"M0 0 X5\"/>",
        "<rect width=\"10%\" height=\"1\"/>",
    })
    void recusaOQueNaoEDesenhoSimplesOuPodeSerPerigoso(String corpo) {
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg(corpo)));
    }

    @Test
    void textoTemMensagemQueOrienta() {
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<text>Câmara</text>")));
        assertTrue(e.getMessage().contains("converta o texto em contornos"), e.getMessage());
    }

    @Test
    void recusaDoctypeEEntidadesExternas() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<svg " + NS + " viewBox=\"0 0 1 1\"><title>&x;</title><rect width=\"1\" height=\"1\"/></svg>";
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(xxe));
        assertTrue(e.getMessage().contains("DOCTYPE"), e.getMessage());
        String bomba = "<!DOCTYPE svg [<!ENTITY a \"aaaaaaaaaa\"><!ENTITY b \"&a;&a;&a;&a;&a;&a;\">]>"
                + "<svg " + NS + " viewBox=\"0 0 1 1\"><title>&b;</title><rect width=\"1\" height=\"1\"/></svg>";
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(bomba));
    }

    @Test
    void recusaArquivoQueNaoESvg() {
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler("<html><body/></html>"));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler("isto não é XML"));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler("<svg " + NS + " viewBox=\"0 0 1 1\"><rect"));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(""));
    }

    @Test
    void recusaLogoComplexaDemais() {
        StringBuilder d = new StringBuilder("M0 0");
        for (int i = 0; i < LeitorDeSvg.MAX_SEGMENTOS + 1; i++) {
            d.append(" l1 0");
        }
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.ler(svg("<path d=\"" + d + "\"/>")));
        assertTrue(e.getMessage().contains("complexa demais"), e.getMessage());
    }

    @Test
    void medidasEUnidades() {
        assertEquals(10, LeitorDeSvg.medida("10"));
        assertEquals(10, LeitorDeSvg.medida("10px"));
        assertEquals(-2.5, LeitorDeSvg.medida(" -2.5mm "));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.medida("50%"));
        assertThrows(ErroDeDominio.class, () -> LeitorDeSvg.medida("dez"));
        assertArrayEquals(new double[] {1, 2, 3, -4}, LeitorDeSvg.numeros("1,2 3-4"), 1e-9);
    }
}
