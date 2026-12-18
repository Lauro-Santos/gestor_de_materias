package gestormaterias.dominio.selo;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.DesenhoVetorial.Forma;
import gestormaterias.dominio.selo.DesenhoVetorial.Segmento;
import gestormaterias.dominio.selo.DesenhoVetorial.TipoDeSegmento;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Leitor próprio de um subconjunto de SVG para a logo do selo (§4, RF069–076), sem biblioteca
 * adicional. Como a logo é recolorida numa cor só, bastam as formas: caminhos (todos os
 * comandos, inclusive arcos), retângulos (com cantos arredondados), círculos, elipses, linhas,
 * polilinhas e polígonos, em grupos, com transformações, preenchimento, contorno e opacidade.
 *
 * <p>Sanitização (REFERÊNCIA do §4): o arquivo é recusado — nunca "limpo" silenciosamente, para
 * que a logo no selo não fique diferente da enviada — se tiver DTD ou entidades, scripts,
 * atributos de evento ({@code on...}), referências a outros arquivos ou elementos ({@code href}),
 * imagem embutida, texto (deve ser convertido em contornos), {@code <use>}, folha de estilo
 * {@code <style>}, gradiente ou padrão, máscara, recorte ou filtro. Metadados e elementos de
 * outros espaços de nomes (anotações de editores como o Inkscape) são ignorados.
 */
public final class LeitorDeSvg {
    static final String SVG_NS = "http://www.w3.org/2000/svg";
    /** Limite de complexidade, para não pesar no selo de cada página. */
    public static final int MAX_SEGMENTOS = 50_000;
    private static final int MAX_PROFUNDIDADE = 64;
    private static final double K = 0.5522847498307936; // círculo por 4 curvas de Bézier

    private static final Set<String> FORMAS = Set.of("path", "rect", "circle", "ellipse", "line", "polyline", "polygon");
    private static final Set<String> IGNORADOS = Set.of("title", "desc", "metadata");
    private static final Set<String> PROIBIDOS_SEMPRE = Set.of("script", "foreignObject", "image", "use", "style",
            "a", "iframe", "animate", "animateTransform", "animateMotion", "set", "audio", "video");

    private LeitorDeSvg() {}

    /** @throws ErroDeDominio com o motivo, se o SVG não for aceito */
    public static DesenhoVetorial ler(String svg) {
        Document doc = analisar(svg);
        Element raiz = doc.getDocumentElement();
        if (!"svg".equals(nome(raiz)) || !svgNs(raiz)) {
            throw new ErroDeDominio("o arquivo não é um SVG");
        }
        double[] vb = areaVisivel(raiz);
        LeitorDeSvg.Contexto ctx = new Contexto();
        percorrerFilhos(raiz, Estilo.PADRAO.herdar(raiz), Matriz.IDENTIDADE, ctx, 0);
        if (ctx.formas.isEmpty()) {
            throw new ErroDeDominio("a logo não tem nenhuma forma visível");
        }
        return new DesenhoVetorial(vb[0], vb[1], vb[2], vb[3], ctx.formas);
    }

    private static final class Contexto {
        final List<Forma> formas = new ArrayList<>();
        int segmentos;
    }

    // ------------------------------------------------------------------ XML seguro

    private static Document analisar(String svg) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            b.setErrorHandler(null);
            b.setEntityResolver((p, s) -> {
                throw new SAXException("entidades externas não são aceitas");
            });
            return b.parse(new InputSource(new StringReader(svg)));
        } catch (SAXException e) {
            String m = String.valueOf(e.getMessage());
            throw new ErroDeDominio(m.contains("DOCTYPE") ? "o SVG tem declaração DOCTYPE, que não é aceita"
                    : "o arquivo não é um XML válido (" + m + ")");
        } catch (IOException | ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String nome(Node n) {
        return n.getLocalName() != null ? n.getLocalName() : n.getNodeName();
    }

    private static boolean svgNs(Node n) {
        return n.getNamespaceURI() == null || SVG_NS.equals(n.getNamespaceURI());
    }

    // ------------------------------------------------------------------ percurso

    private static void percorrerFilhos(Element pai, Estilo estilo, Matriz m, Contexto ctx, int prof) {
        if (prof > MAX_PROFUNDIDADE) {
            throw new ErroDeDominio("o SVG tem grupos aninhados demais");
        }
        for (Node n = pai.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                elemento((Element) n, estilo, m, ctx, prof + 1);
            }
        }
    }

    private static void elemento(Element e, Estilo herdado, Matriz m, Contexto ctx, int prof) {
        String nome = nome(e);
        if (!svgNs(e)) {
            exigirSemPerigo(e, true); // metadados de editores: ignorados, mas nunca com script
            return;
        }
        if (PROIBIDOS_SEMPRE.contains(nome)) {
            throw new ErroDeDominio(switch (nome) {
                case "script" -> "o SVG tem script, o que não é aceito";
                case "image" -> "o SVG tem imagem embutida (bitmap); use uma logo só vetorial";
                case "use" -> "o SVG usa <use> (referência a outro elemento); desagrupe os clones no editor";
                case "style" -> "o SVG tem folha de estilo <style>; exporte com os estilos nos próprios elementos";
                default -> "o SVG tem o elemento <" + nome + ">, que não é aceito";
            });
        }
        if (nome.equals("text") || nome.equals("tspan") || nome.equals("textPath")) {
            throw new ErroDeDominio("o SVG tem texto; converta o texto em contornos (curvas) no editor antes de enviar");
        }
        if (IGNORADOS.contains(nome)) {
            exigirSemPerigo(e, true);
            return;
        }
        if (nome.equals("defs")) {
            exigirSemPerigo(e, true); // gradientes e afins só servem se referenciados, e a referência é recusada
            return;
        }
        exigirSemPerigo(e, false);
        if (!nome.equals("g") && !nome.equals("svg") && !FORMAS.contains(nome)) {
            // gradientes, padrões, recortes etc. fora de <defs> também caem aqui
            throw new ErroDeDominio("o SVG tem o elemento <" + nome + ">, que não é aceito na logo");
        }
        if (nome.equals("svg")) {
            throw new ErroDeDominio("o SVG tem outro <svg> dentro; desagrupe no editor");
        }
        Estilo estilo = herdado.herdar(e);
        if (!estilo.visivel) {
            return;
        }
        Matriz mm = m.vezes(Matriz.ler(atributo(e, "transform")));
        if (nome.equals("g")) {
            percorrerFilhos(e, estilo, mm, ctx, prof);
            return;
        }
        // dentro de uma forma só cabem título e descrição; animações e o resto mudariam o desenho
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                Element f = (Element) n;
                if (svgNs(f) && !IGNORADOS.contains(nome(f))) {
                    throw new ErroDeDominio("o SVG tem <" + nome(f) + "> dentro de <" + nome + ">, o que não é aceito na logo");
                }
                exigirSemPerigo(f, true);
            }
        }
        List<Segmento> caminho = new ArrayList<>();
        Caminho c = new Caminho(caminho, mm);
        switch (nome) {
            case "path" -> c.dados(atributo(e, "d"));
            case "rect" -> retangulo(e, c);
            case "circle" -> {
                double r = comprimento(e, "r");
                elipse(c, comprimento(e, "cx"), comprimento(e, "cy"), r, r);
            }
            case "ellipse" -> elipse(c, comprimento(e, "cx"), comprimento(e, "cy"), comprimento(e, "rx"), comprimento(e, "ry"));
            case "line" -> {
                c.mover(comprimento(e, "x1"), comprimento(e, "y1"));
                c.linha(comprimento(e, "x2"), comprimento(e, "y2"));
            }
            case "polyline", "polygon" -> {
                double[] p = numeros(atributo(e, "points"));
                for (int i = 0; i + 1 < p.length; i += 2) {
                    if (i == 0) {
                        c.mover(p[0], p[1]);
                    } else {
                        c.linha(p[i], p[i + 1]);
                    }
                }
                if (nome.equals("polygon") && p.length >= 4) {
                    c.fechar();
                }
            }
            default -> throw new IllegalStateException(nome);
        }
        if (caminho.isEmpty()) {
            return;
        }
        // <line> não tem área; nas demais (inclusive <polyline>, como no SVG) o preenchimento vale
        Double preenche = nome.equals("line") ? null
                : estilo.luminosidade(estilo.preenchimento, estilo.opacidadeDoPreenchimento);
        Double contorno = estilo.larguraDoContorno > 0
                ? estilo.luminosidade(estilo.contorno, estilo.opacidadeDoContorno) : null;
        if (preenche == null && contorno == null) {
            return;
        }
        ctx.segmentos += caminho.size();
        if (ctx.segmentos > MAX_SEGMENTOS) {
            throw new ErroDeDominio("a logo é complexa demais (mais de " + MAX_SEGMENTOS + " segmentos); simplifique-a no editor");
        }
        ctx.formas.add(new Forma(caminho, preenche, estilo.parImpar, contorno,
                estilo.larguraDoContorno * mm.escalaMedia()));
    }

    /** Recusa o que pode executar código ou buscar algo fora do arquivo, também nos elementos ignorados. */
    private static void exigirSemPerigo(Element e, boolean filhos) {
        NamedNodeMap at = e.getAttributes();
        for (int i = 0; i < at.getLength(); i++) {
            Attr a = (Attr) at.item(i);
            String n = nome(a).toLowerCase(Locale.ROOT);
            String v = a.getValue().trim().toLowerCase(Locale.ROOT);
            if (n.startsWith("on")) {
                throw new ErroDeDominio("o SVG tem atributo de evento (" + nome(a) + "), o que não é aceito");
            }
            if (n.equals("href")) {
                throw new ErroDeDominio("o SVG faz referência a outro arquivo ou elemento (href), o que não é aceito");
            }
            if (v.contains("javascript:")) {
                throw new ErroDeDominio("o SVG tem script, o que não é aceito");
            }
            if ((n.equals("clip-path") || n.equals("mask") || n.equals("filter")) && !v.equals("none")) {
                throw new ErroDeDominio("o SVG usa " + n + ", que mudaria o desenho; remova-o no editor");
            }
        }
        if (filhos) {
            for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n.getNodeType() == Node.ELEMENT_NODE) {
                    Element f = (Element) n;
                    if (svgNs(f) && Set.of("script", "foreignObject", "image").contains(nome(f))) {
                        throw new ErroDeDominio(nome(f).equals("image")
                                ? "o SVG tem imagem embutida (bitmap); use uma logo só vetorial"
                                : "o SVG tem o elemento <" + nome(f) + ">, que não é aceito");
                    }
                    exigirSemPerigo(f, true);
                }
            }
        }
    }

    private static String atributo(Element e, String nome) {
        return e.hasAttribute(nome) ? e.getAttribute(nome) : null;
    }

    // ------------------------------------------------------------------ área visível e medidas

    private static double[] areaVisivel(Element raiz) {
        String vb = atributo(raiz, "viewBox");
        if (vb != null && !vb.isBlank()) {
            double[] n = numeros(vb);
            if (n.length != 4 || !(n[2] > 0) || !(n[3] > 0)) {
                throw new ErroDeDominio("o viewBox do SVG é inválido: " + vb);
            }
            return n;
        }
        String w = atributo(raiz, "width"), h = atributo(raiz, "height");
        if (w == null || h == null) {
            throw new ErroDeDominio("o SVG não informa o tamanho (viewBox ou largura e altura)");
        }
        double lw = medida(w), lh = medida(h);
        if (!(lw > 0) || !(lh > 0)) {
            throw new ErroDeDominio("o tamanho do SVG é inválido");
        }
        return new double[] {0, 0, lw, lh};
    }

    private static double comprimento(Element e, String nome) {
        String v = atributo(e, nome);
        return v == null || v.isBlank() ? 0 : medida(v);
    }

    /** Número com unidade absoluta opcional (a proporção é o que importa); porcentagem não é aceita. */
    static double medida(String v) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.endsWith("%")) {
            throw new ErroDeDominio("o SVG usa medida em porcentagem (" + v + "); use números absolutos");
        }
        for (String u : List.of("px", "pt", "mm", "cm", "in", "pc")) {
            if (s.endsWith(u)) {
                s = s.substring(0, s.length() - 2).trim();
                break;
            }
        }
        try {
            double d = Double.parseDouble(s);
            if (!Double.isFinite(d)) {
                throw new NumberFormatException();
            }
            return d;
        } catch (NumberFormatException ex) {
            throw new ErroDeDominio("medida inválida no SVG: " + v);
        }
    }

    static double[] numeros(String s) {
        if (s == null) {
            return new double[0];
        }
        Leitura l = new Leitura(s);
        List<Double> r = new ArrayList<>();
        while (l.temNumero()) {
            r.add(l.numero());
        }
        l.pularSeparadores();
        if (!l.fim()) {
            throw new ErroDeDominio("lista de números inválida no SVG: " + abreviar(s));
        }
        return r.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static String abreviar(String s) {
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    // ------------------------------------------------------------------ formas simples

    private static void retangulo(Element e, Caminho c) {
        double x = comprimento(e, "x"), y = comprimento(e, "y");
        double w = comprimento(e, "width"), h = comprimento(e, "height");
        if (!(w > 0) || !(h > 0)) {
            return;
        }
        String srx = atributo(e, "rx"), sry = atributo(e, "ry");
        double rx = srx == null || srx.equals("auto") ? -1 : medida(srx);
        double ry = sry == null || sry.equals("auto") ? -1 : medida(sry);
        if (rx < 0) {
            rx = Math.max(ry, 0);
        }
        if (ry < 0) {
            ry = rx;
        }
        rx = Math.min(rx, w / 2);
        ry = Math.min(ry, h / 2);
        if (rx <= 0 || ry <= 0) {
            c.mover(x, y);
            c.linha(x + w, y);
            c.linha(x + w, y + h);
            c.linha(x, y + h);
            c.fechar();
            return;
        }
        double kx = rx * K, ky = ry * K;
        c.mover(x + rx, y);
        c.linha(x + w - rx, y);
        c.curva(x + w - rx + kx, y, x + w, y + ry - ky, x + w, y + ry);
        c.linha(x + w, y + h - ry);
        c.curva(x + w, y + h - ry + ky, x + w - rx + kx, y + h, x + w - rx, y + h);
        c.linha(x + rx, y + h);
        c.curva(x + rx - kx, y + h, x, y + h - ry + ky, x, y + h - ry);
        c.linha(x, y + ry);
        c.curva(x, y + ry - ky, x + rx - kx, y, x + rx, y);
        c.fechar();
    }

    private static void elipse(Caminho c, double cx, double cy, double rx, double ry) {
        if (!(rx > 0) || !(ry > 0)) {
            return;
        }
        double kx = rx * K, ky = ry * K;
        c.mover(cx + rx, cy);
        c.curva(cx + rx, cy + ky, cx + kx, cy + ry, cx, cy + ry);
        c.curva(cx - kx, cy + ry, cx - rx, cy + ky, cx - rx, cy);
        c.curva(cx - rx, cy - ky, cx - kx, cy - ry, cx, cy - ry);
        c.curva(cx + kx, cy - ry, cx + rx, cy - ky, cx + rx, cy);
        c.fechar();
    }

    // ------------------------------------------------------------------ caminho

    /** Constrói o caminho já transformado. Guarda o ponto atual e o de controle, nas coordenadas locais. */
    private static final class Caminho {
        final List<Segmento> saida;
        final Matriz m;
        double cx, cy, inicioX, inicioY, ctrlX, ctrlY;
        char ultimo = ' ';
        boolean aberto;

        Caminho(List<Segmento> saida, Matriz m) {
            this.saida = saida;
            this.m = m;
        }

        void mover(double x, double y) {
            saida.add(new Segmento(TipoDeSegmento.MOVER, m.aplicar(x, y)));
            cx = inicioX = x;
            cy = inicioY = y;
            aberto = true;
        }

        void linha(double x, double y) {
            exigirInicio();
            saida.add(new Segmento(TipoDeSegmento.LINHA, m.aplicar(x, y)));
            cx = x;
            cy = y;
        }

        void curva(double x1, double y1, double x2, double y2, double x, double y) {
            exigirInicio();
            double[] a = m.aplicar(x1, y1), b = m.aplicar(x2, y2), p = m.aplicar(x, y);
            saida.add(new Segmento(TipoDeSegmento.CURVA, new double[] {a[0], a[1], b[0], b[1], p[0], p[1]}));
            ctrlX = x2;
            ctrlY = y2;
            cx = x;
            cy = y;
        }

        void fechar() {
            if (aberto) {
                saida.add(new Segmento(TipoDeSegmento.FECHAR, new double[0]));
                cx = inicioX;
                cy = inicioY;
            }
        }

        private void exigirInicio() {
            if (!aberto) {
                throw new ErroDeDominio("caminho do SVG sem ponto inicial (M)");
            }
        }

        /** Dados de um {@code <path d="...">}. */
        void dados(String d) {
            if (d == null || d.isBlank()) {
                return;
            }
            Leitura l = new Leitura(d);
            char cmd = ' ';
            while (true) {
                l.pularSeparadores();
                if (l.fim()) {
                    break;
                }
                char ch = l.olhar();
                if (Character.isLetter(ch) && ch != 'e' && ch != 'E') {
                    cmd = ch;
                    l.avancar();
                } else if (cmd == ' ') {
                    throw new ErroDeDominio("caminho do SVG inválido: " + abreviar(d));
                } else if (cmd == 'M') {
                    cmd = 'L'; // pares seguintes a um M são linhas
                } else if (cmd == 'm') {
                    cmd = 'l';
                } else if (cmd == 'Z' || cmd == 'z') {
                    throw new ErroDeDominio("caminho do SVG inválido: número depois de Z");
                }
                comando(cmd, l);
            }
        }

        private void comando(char cmd, Leitura l) {
            boolean rel = Character.isLowerCase(cmd);
            double ox = rel ? cx : 0, oy = rel ? cy : 0;
            char c = Character.toUpperCase(cmd);
            switch (c) {
                case 'M' -> mover(ox + l.numero(), oy + l.numero());
                case 'L' -> linha(ox + l.numero(), oy + l.numero());
                case 'H' -> linha(ox + l.numero(), cy);
                case 'V' -> linha(cx, oy + l.numero());
                case 'C' -> curva(ox + l.numero(), oy + l.numero(), ox + l.numero(), oy + l.numero(),
                        ox + l.numero(), oy + l.numero());
                case 'S' -> {
                    double[] r = reflexo('C', 'S');
                    curva(r[0], r[1], ox + l.numero(), oy + l.numero(), ox + l.numero(), oy + l.numero());
                }
                case 'Q' -> quadratica(ox + l.numero(), oy + l.numero(), ox + l.numero(), oy + l.numero());
                case 'T' -> {
                    double[] r = reflexo('Q', 'T');
                    quadratica(r[0], r[1], ox + l.numero(), oy + l.numero());
                }
                case 'A' -> {
                    double rx = l.numero(), ry = l.numero(), rot = l.numero();
                    boolean grande = l.bandeira(), horario = l.bandeira();
                    arco(rx, ry, rot, grande, horario, ox + l.numero(), oy + l.numero());
                }
                case 'Z' -> fechar();
                default -> throw new ErroDeDominio("comando de caminho do SVG desconhecido: " + cmd);
            }
            ultimo = c;
        }

        /** Ponto de controle refletido para S e T; sem curva anterior do mesmo tipo, o ponto atual. */
        private double[] reflexo(char a, char b) {
            if (ultimo == a || ultimo == b) {
                return new double[] {2 * cx - ctrlX, 2 * cy - ctrlY};
            }
            return new double[] {cx, cy};
        }

        private void quadratica(double qx, double qy, double x, double y) {
            double x0 = cx, y0 = cy;
            curva(x0 + 2.0 / 3 * (qx - x0), y0 + 2.0 / 3 * (qy - y0), x + 2.0 / 3 * (qx - x), y + 2.0 / 3 * (qy - y), x, y);
            ctrlX = qx; // a reflexão de T usa o controle da quadrática
            ctrlY = qy;
        }

        /** Arco elíptico (SVG 1.1, apêndice F.6) convertido em curvas de no máximo 90°. */
        private void arco(double rx, double ry, double rotGraus, boolean grande, boolean horario, double x, double y) {
            double x1 = cx, y1 = cy;
            if (x1 == x && y1 == y) {
                return;
            }
            rx = Math.abs(rx);
            ry = Math.abs(ry);
            if (rx == 0 || ry == 0) {
                linha(x, y);
                return;
            }
            double phi = Math.toRadians(rotGraus % 360), cos = Math.cos(phi), sin = Math.sin(phi);
            double dx = (x1 - x) / 2, dy = (y1 - y) / 2;
            double x1p = cos * dx + sin * dy, y1p = -sin * dx + cos * dy;
            double lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
            if (lambda > 1) {
                double s = Math.sqrt(lambda);
                rx *= s;
                ry *= s;
            }
            double num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;
            double den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
            double coef = Math.sqrt(Math.max(0, num / den)) * (grande == horario ? -1 : 1);
            double cxp = coef * rx * y1p / ry, cyp = -coef * ry * x1p / rx;
            double ccx = cos * cxp - sin * cyp + (x1 + x) / 2, ccy = sin * cxp + cos * cyp + (y1 + y) / 2;
            double t1 = angulo(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);
            double dt = angulo((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry);
            if (!horario && dt > 0) {
                dt -= 2 * Math.PI;
            } else if (horario && dt < 0) {
                dt += 2 * Math.PI;
            }
            int partes = (int) Math.ceil(Math.abs(dt) / (Math.PI / 2) - 1e-9);
            double passo = dt / partes;
            double alfa = 4.0 / 3 * Math.tan(passo / 4);
            double t = t1;
            for (int i = 0; i < partes; i++) {
                double c1 = Math.cos(t), s1 = Math.sin(t), c2 = Math.cos(t + passo), s2 = Math.sin(t + passo);
                double[] p1 = ponto(ccx, ccy, rx, ry, cos, sin, c1 - alfa * s1, s1 + alfa * c1);
                double[] p2 = ponto(ccx, ccy, rx, ry, cos, sin, c2 + alfa * s2, s2 - alfa * c2);
                double[] p = i == partes - 1 ? new double[] {x, y} : ponto(ccx, ccy, rx, ry, cos, sin, c2, s2);
                curva(p1[0], p1[1], p2[0], p2[1], p[0], p[1]);
                t += passo;
            }
        }

        private static double[] ponto(double ccx, double ccy, double rx, double ry, double cos, double sin,
                double u, double v) {
            double px = rx * u, py = ry * v;
            return new double[] {cos * px - sin * py + ccx, sin * px + cos * py + ccy};
        }

        private static double angulo(double ux, double uy, double vx, double vy) {
            return Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy);
        }
    }

    // ------------------------------------------------------------------ leitura de números

    /** Números do SVG: "1.5.5" são dois números, "-1e-3" é um, bandeiras de arco podem vir coladas ("011"). */
    private static final class Leitura {
        final String s;
        int i;

        Leitura(String s) {
            this.s = s;
        }

        boolean fim() {
            return i >= s.length();
        }

        char olhar() {
            return s.charAt(i);
        }

        void avancar() {
            i++;
        }

        void pularSeparadores() {
            while (!fim() && (Character.isWhitespace(olhar()) || olhar() == ',')) {
                i++;
            }
        }

        boolean temNumero() {
            pularSeparadores();
            if (fim()) {
                return false;
            }
            char c = olhar();
            return Character.isDigit(c) || c == '.' || c == '-' || c == '+';
        }

        double numero() {
            if (!temNumero()) {
                throw new ErroDeDominio("número esperado no SVG: " + abreviar(s.substring(Math.min(i, s.length()))));
            }
            int ini = i;
            if (olhar() == '+' || olhar() == '-') {
                i++;
            }
            boolean ponto = false, digito = false;
            while (!fim()) {
                char c = olhar();
                if (Character.isDigit(c)) {
                    digito = true;
                } else if (c == '.' && !ponto) {
                    ponto = true;
                } else {
                    break;
                }
                i++;
            }
            if (!fim() && (olhar() == 'e' || olhar() == 'E') && digito) {
                int volta = i;
                i++;
                if (!fim() && (olhar() == '+' || olhar() == '-')) {
                    i++;
                }
                int expIni = i;
                while (!fim() && Character.isDigit(olhar())) {
                    i++;
                }
                if (i == expIni) {
                    i = volta;
                }
            }
            if (!digito) {
                throw new ErroDeDominio("número inválido no SVG: " + abreviar(s.substring(ini)));
            }
            double d = Double.parseDouble(s.substring(ini, i));
            if (!Double.isFinite(d)) {
                throw new ErroDeDominio("número inválido no SVG");
            }
            return d;
        }

        boolean bandeira() {
            pularSeparadores();
            if (!fim() && (olhar() == '0' || olhar() == '1')) {
                return s.charAt(i++) == '1';
            }
            throw new ErroDeDominio("bandeira de arco inválida no SVG");
        }
    }

    // ------------------------------------------------------------------ transformações

    /** Matriz afim [a c e; b d f], como no SVG. */
    record Matriz(double a, double b, double c, double d, double e, double f) {
        static final Matriz IDENTIDADE = new Matriz(1, 0, 0, 1, 0, 0);

        Matriz vezes(Matriz o) {
            return new Matriz(a * o.a + c * o.b, b * o.a + d * o.b, a * o.c + c * o.d, b * o.c + d * o.d,
                    a * o.e + c * o.f + e, b * o.e + d * o.f + f);
        }

        double[] aplicar(double x, double y) {
            return new double[] {a * x + c * y + e, b * x + d * y + f};
        }

        /** Fator de escala para a largura do contorno (exato sem distorção). */
        double escalaMedia() {
            return Math.sqrt(Math.abs(a * d - b * c));
        }

        static Matriz ler(String t) {
            Matriz m = IDENTIDADE;
            if (t == null || t.isBlank()) {
                return m;
            }
            java.util.regex.Matcher x = java.util.regex.Pattern
                    .compile("\\s*,?\\s*([a-zA-Z]+)\\s*\\(([^)]*)\\)").matcher(t);
            int fim = 0;
            while (x.find()) {
                if (x.start() != fim) {
                    break;
                }
                fim = x.end();
                double[] n = numeros(x.group(2));
                m = m.vezes(switch (x.group(1)) {
                    case "matrix" -> n.length == 6 ? new Matriz(n[0], n[1], n[2], n[3], n[4], n[5]) : invalida(t);
                    case "translate" -> n.length == 1 ? new Matriz(1, 0, 0, 1, n[0], 0)
                            : n.length == 2 ? new Matriz(1, 0, 0, 1, n[0], n[1]) : invalida(t);
                    case "scale" -> n.length == 1 ? new Matriz(n[0], 0, 0, n[0], 0, 0)
                            : n.length == 2 ? new Matriz(n[0], 0, 0, n[1], 0, 0) : invalida(t);
                    case "rotate" -> {
                        if (n.length != 1 && n.length != 3) {
                            yield invalida(t);
                        }
                        double r = Math.toRadians(n[0]), co = Math.cos(r), si = Math.sin(r);
                        Matriz rot = new Matriz(co, si, -si, co, 0, 0);
                        yield n.length == 1 ? rot : new Matriz(1, 0, 0, 1, n[1], n[2]).vezes(rot)
                                .vezes(new Matriz(1, 0, 0, 1, -n[1], -n[2]));
                    }
                    case "skewX" -> n.length == 1 ? new Matriz(1, 0, Math.tan(Math.toRadians(n[0])), 1, 0, 0) : invalida(t);
                    case "skewY" -> n.length == 1 ? new Matriz(1, Math.tan(Math.toRadians(n[0])), 0, 1, 0, 0) : invalida(t);
                    default -> invalida(t);
                });
            }
            if (!t.substring(fim).isBlank()) {
                invalida(t);
            }
            return m;
        }

        private static Matriz invalida(String t) {
            throw new ErroDeDominio("transformação inválida no SVG: " + abreviar(t));
        }
    }

    // ------------------------------------------------------------------ estilo e cores

    /** Propriedades de apresentação herdadas. Cores como luminosidade (0..1); nulo = "none". */
    private static final class Estilo {
        static final Estilo PADRAO = new Estilo(0.0, null, 1, 1, 1, 1, false, true);

        final Double preenchimento;
        final Double contorno;
        final double larguraDoContorno;
        final double opacidadeDoPreenchimento;
        final double opacidadeDoContorno;
        final double opacidade; // do elemento, multiplicada pela dos grupos
        final boolean parImpar;
        final boolean visivel;

        Estilo(Double preenchimento, Double contorno, double larguraDoContorno, double opP, double opC,
                double opacidade, boolean parImpar, boolean visivel) {
            this.preenchimento = preenchimento;
            this.contorno = contorno;
            this.larguraDoContorno = larguraDoContorno;
            this.opacidadeDoPreenchimento = opP;
            this.opacidadeDoContorno = opC;
            this.opacidade = opacidade;
            this.parImpar = parImpar;
            this.visivel = visivel;
        }

        Estilo herdar(Element e) {
            Map<String, String> p = new HashMap<>();
            for (String n : List.of("fill", "stroke", "stroke-width", "fill-opacity", "stroke-opacity", "opacity",
                    "fill-rule", "display", "visibility", "clip-path", "mask", "filter")) {
                if (e.hasAttribute(n)) {
                    p.put(n, e.getAttribute(n).trim());
                }
            }
            String style = e.getAttribute("style");
            if (style != null && !style.isBlank()) {
                for (String decl : style.split(";")) {
                    int dp = decl.indexOf(':');
                    if (dp > 0) {
                        String k = decl.substring(0, dp).trim().toLowerCase(Locale.ROOT);
                        String v = decl.substring(dp + 1).replace("!important", "").trim();
                        p.put(k, v);
                    }
                }
            }
            for (String n : List.of("clip-path", "mask", "filter")) {
                String v = p.get(n);
                if (v != null && !v.equalsIgnoreCase("none")) {
                    throw new ErroDeDominio("o SVG usa " + n + ", que mudaria o desenho; remova-o no editor");
                }
            }
            Double fill = p.containsKey("fill") ? cor(p.get("fill"), preenchimento) : preenchimento;
            Double stroke = p.containsKey("stroke") ? cor(p.get("stroke"), contorno) : contorno;
            double sw = p.containsKey("stroke-width") ? medidaNaoNegativa(p.get("stroke-width")) : larguraDoContorno;
            double fo = p.containsKey("fill-opacity") ? fracao(p.get("fill-opacity")) : opacidadeDoPreenchimento;
            double so = p.containsKey("stroke-opacity") ? fracao(p.get("stroke-opacity")) : opacidadeDoContorno;
            double op = opacidade * (p.containsKey("opacity") ? fracao(p.get("opacity")) : 1);
            boolean eo = p.containsKey("fill-rule") ? p.get("fill-rule").equalsIgnoreCase("evenodd") : parImpar;
            boolean vis = visivel && !"none".equalsIgnoreCase(p.get("display"))
                    && !"hidden".equalsIgnoreCase(p.get("visibility"));
            return new Estilo(fill, stroke, sw, fo, so, op, eo, vis);
        }

        /** Luminosidade final, já clareada pela opacidade (desenho sobre papel branco); nulo se invisível. */
        Double luminosidade(Double cor, double opacidadeDaCor) {
            if (cor == null) {
                return null;
            }
            double a = opacidadeDaCor * opacidade;
            if (a <= 0) {
                return null;
            }
            return 1 - (1 - cor) * a;
        }

        private static double medidaNaoNegativa(String v) {
            double d = medida(v);
            if (d < 0) {
                throw new ErroDeDominio("largura de contorno negativa no SVG");
            }
            return d;
        }

        private static double fracao(String v) {
            String s = v.trim();
            double d = s.endsWith("%") ? medidaPct(s) : medida(s);
            return Math.max(0, Math.min(1, d));
        }

        private static double medidaPct(String s) {
            try {
                return Double.parseDouble(s.substring(0, s.length() - 1)) / 100;
            } catch (NumberFormatException e) {
                throw new ErroDeDominio("opacidade inválida no SVG: " + s);
            }
        }
    }

    private static final Map<String, int[]> NOMES = Map.ofEntries(
            Map.entry("black", new int[] {0, 0, 0}), Map.entry("white", new int[] {255, 255, 255}),
            Map.entry("red", new int[] {255, 0, 0}), Map.entry("green", new int[] {0, 128, 0}),
            Map.entry("blue", new int[] {0, 0, 255}), Map.entry("yellow", new int[] {255, 255, 0}),
            Map.entry("gray", new int[] {128, 128, 128}), Map.entry("grey", new int[] {128, 128, 128}),
            Map.entry("silver", new int[] {192, 192, 192}), Map.entry("maroon", new int[] {128, 0, 0}),
            Map.entry("navy", new int[] {0, 0, 128}), Map.entry("olive", new int[] {128, 128, 0}),
            Map.entry("purple", new int[] {128, 0, 128}), Map.entry("teal", new int[] {0, 128, 128}),
            Map.entry("lime", new int[] {0, 255, 0}), Map.entry("aqua", new int[] {0, 255, 255}),
            Map.entry("fuchsia", new int[] {255, 0, 255}), Map.entry("orange", new int[] {255, 165, 0}),
            Map.entry("gold", new int[] {255, 215, 0}), Map.entry("darkgreen", new int[] {0, 100, 0}),
            Map.entry("darkblue", new int[] {0, 0, 139}), Map.entry("darkred", new int[] {139, 0, 0}),
            Map.entry("lightgray", new int[] {211, 211, 211}), Map.entry("lightgrey", new int[] {211, 211, 211}),
            Map.entry("darkgray", new int[] {169, 169, 169}), Map.entry("darkgrey", new int[] {169, 169, 169}));

    /** Luminosidade (Rec. 709) da cor; "none" e "transparent" dão nulo; "inherit" mantém a herdada. */
    static Double cor(String v, Double herdada) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.equals("none") || s.equals("transparent")) {
            return null;
        }
        if (s.equals("inherit")) {
            return herdada;
        }
        if (s.equals("currentcolor")) {
            return 0.0;
        }
        if (s.startsWith("url(")) {
            throw new ErroDeDominio("o SVG usa gradiente ou padrão (" + abreviar(v) + "); use cores sólidas");
        }
        int[] rgb;
        if (s.startsWith("#")) {
            String h = s.substring(1);
            try {
                rgb = switch (h.length()) {
                    case 3, 4 -> new int[] {Integer.parseInt("" + h.charAt(0) + h.charAt(0), 16),
                            Integer.parseInt("" + h.charAt(1) + h.charAt(1), 16),
                            Integer.parseInt("" + h.charAt(2) + h.charAt(2), 16)};
                    case 6, 8 -> new int[] {Integer.parseInt(h.substring(0, 2), 16),
                            Integer.parseInt(h.substring(2, 4), 16), Integer.parseInt(h.substring(4, 6), 16)};
                    default -> throw new NumberFormatException();
                };
            } catch (NumberFormatException e) {
                throw new ErroDeDominio("cor inválida no SVG: " + v);
            }
        } else if (s.startsWith("rgb(") || s.startsWith("rgba(")) {
            String dentro = s.substring(s.indexOf('(') + 1, s.lastIndexOf(')') < 0 ? s.length() : s.lastIndexOf(')'));
            String[] p = dentro.split("[,\\s/]+");
            if (p.length < 3) {
                throw new ErroDeDominio("cor inválida no SVG: " + v);
            }
            rgb = new int[3];
            for (int i = 0; i < 3; i++) {
                String c = p[i].trim();
                try {
                    rgb[i] = c.endsWith("%") ? (int) Math.round(Double.parseDouble(c.substring(0, c.length() - 1)) * 2.55)
                            : (int) Math.round(Double.parseDouble(c));
                } catch (NumberFormatException e) {
                    throw new ErroDeDominio("cor inválida no SVG: " + v);
                }
                rgb[i] = Math.max(0, Math.min(255, rgb[i]));
            }
        } else {
            rgb = NOMES.get(s);
            if (rgb == null) {
                throw new ErroDeDominio("cor não reconhecida no SVG: " + v + "; use #rrggbb");
            }
        }
        return (0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]) / 255;
    }
}
