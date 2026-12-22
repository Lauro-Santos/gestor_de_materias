package gestormaterias.apresentacao;

import java.util.Map;
import javafx.scene.Node;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/** Ícones de traço do protótipo (grade de 24 px), desenhados como caminhos vetoriais. */
final class Icones {

    private static String circulo(double cx, double cy, double r) {
        return "M" + (cx - r) + " " + cy + "a" + r + " " + r + " 0 1 0 " + (2 * r) + " 0a" + r + " " + r
                + " 0 1 0 " + (-2 * r) + " 0";
    }

    private static final Map<String, String> CAMINHOS = Map.ofEntries(
            Map.entry("inicio", "M4 11 12 4l8 7v8a1 1 0 0 1-1 1h-5v-6h-4v6H5a1 1 0 0 1-1-1z"),
            Map.entry("protocolar", "M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8zM14 3v5h5M12 11v6M9 14h6"),
            Map.entry("materias", circulo(11, 11, 6) + "M20 20l-4.5-4.5"),
            Map.entry("acervo", "M4 5h6a2 2 0 0 1 2 2v13a2 2 0 0 0-2-2H4zM20 5h-6a2 2 0 0 0-2 2v13a2 2 0 0 1 2-2h6z"),
            Map.entry("relatorios", "M5 20V10M12 20V4M19 20v-7"),
            Map.entry("cadastros", "M16 19v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1" + circulo(9.5, 7.5, 3.5)
                    + "M21 19v-1a4 4 0 0 0-3-3.9M16 4.1a3.5 3.5 0 0 1 0 6.8"),
            Map.entry("admin", "M12 3 4 6v6c0 4.5 3.4 8.3 8 9 4.6-.7 8-4.5 8-9V6zM9 12l2 2 4-4"),
            Map.entry("sair", "M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 16l4-4-4-4M14 12H4"),
            Map.entry("ok", "M5 12l5 5 9-10"),
            Map.entry("aviso", "M12 3 2 20h20zM12 10v4M12 17h.01"),
            Map.entry("erro", circulo(12, 12, 9) + "M12 7v6M12 16.5h.01"),
            Map.entry("info", circulo(12, 12, 9) + "M12 11v6M12 7.5h.01"),
            Map.entry("tema", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z"),
            Map.entry("arquivo", "M12 16V4M7 9l5-5 5 5M5 20h14"));

    private Icones() {
    }

    static Node icone(String nome, double tamanho, Paint cor) {
        SVGPath p = new SVGPath();
        p.setContent(CAMINHOS.get(nome));
        p.setFill(null);
        p.setStroke(cor);
        p.setStrokeWidth(1.8);
        p.setStrokeLineCap(StrokeLineCap.ROUND);
        p.setStrokeLineJoin(StrokeLineJoin.ROUND);
        double escala = tamanho / 24.0;
        p.setScaleX(escala);
        p.setScaleY(escala);
        javafx.scene.Group g = new javafx.scene.Group(p);
        g.setManaged(true);
        g.getStyleClass().add("icone");
        // o caminho é decorativo: o texto ao lado diz o que é
        g.setAccessibleRole(javafx.scene.AccessibleRole.NODE);
        g.setFocusTraversable(false);
        javafx.scene.layout.StackPane caixa = new javafx.scene.layout.StackPane(g);
        caixa.setMinSize(tamanho, tamanho);
        caixa.setPrefSize(tamanho, tamanho);
        caixa.setMaxSize(tamanho, tamanho);
        return caixa;
    }
}
