package gestormaterias.dominio.semelhanca;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Comparação por palavras (§8, "similaridade lexical"), feita no próprio computador.
 *
 * <ul>
 *   <li>TF-IDF com cosseno sobre as raízes: palavras raras entre as ementas comparadas (um nome de
 *       rua, "videomonitoramento") pesam mais que as comuns ("municipal").
 *   <li>Trigramas de letras (coeficiente de Dice): toleram erros de digitação e grafias diferentes.
 * </ul>
 * REFERÊNCIA: nota = 70% TF-IDF + 30% trigramas, a calibrar. O peso de cada palavra é calculado
 * sobre o conjunto comparado (as ementas do exercício), por isso muda conforme ele cresce.
 */
public final class ComparacaoLexica implements MetodoDeComparacao {
    public static final String ID = "lexico";
    static final double PESO_TFIDF = 0.7;
    static final double PESO_TRIGRAMAS = 0.3;

    private final PreparadorDeTexto preparador;

    public ComparacaoLexica(PreparadorDeTexto preparador) {
        this.preparador = Objects.requireNonNull(preparador);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String descricao() {
        return "por palavras";
    }

    @Override
    public List<Nota> comparar(String ementa, List<String> candidatas) {
        List<TextoPreparado> todos = unificar(concat(preparador.preparar(ementa),
                candidatas.stream().map(preparador::preparar).toList()));
        TextoPreparado q = todos.getLast();
        List<TextoPreparado> cs = todos.subList(0, todos.size() - 1);
        // frequência de documento de cada raiz, contando a ementa nova
        Map<String, Integer> df = new HashMap<>();
        for (TextoPreparado t : concat(q, cs)) {
            raizes(t).forEach(r -> df.merge(r, 1, Integer::sum));
        }
        int n = cs.size() + 1;
        Map<String, Double> vq = vetor(q, df, n);
        Set<String> tq = trigramas(q);
        List<Nota> notas = new ArrayList<>(cs.size());
        for (TextoPreparado c : cs) {
            Map<String, Double> vc = vetor(c, df, n);
            double nota = PESO_TFIDF * cosseno(vq, vc) + PESO_TRIGRAMAS * dice(tq, trigramas(c));
            notas.add(new Nota(Math.max(0, Math.min(1, nota)), emComum(q, c, df, n)));
        }
        return notas;
    }

    /**
     * A mesma palavra escrita com e sem acento ("câmeras", "cameras"; "instalação", "instalaçao")
     * pode ter raízes diferentes, porque o radical depende dos acentos. Todas as ocorrências de uma
     * palavra sem acento recebem a mesma raiz: a da forma acentuada, se houver.
     */
    static List<TextoPreparado> unificar(List<TextoPreparado> textos) {
        Map<String, String> raizDe = new HashMap<>(); // palavra sem acento → raiz
        for (boolean acentuadas : new boolean[] {true, false}) { // primeiro as formas acentuadas
            for (TextoPreparado t : textos) {
                for (TextoPreparado.Termo x : t.termos()) {
                    if (acentuadas != x.palavra().equals(x.semAcento())) {
                        raizDe.putIfAbsent(x.semAcento(), x.raiz());
                    }
                }
            }
        }
        List<TextoPreparado> out = new ArrayList<>(textos.size());
        for (TextoPreparado t : textos) {
            out.add(new TextoPreparado(t.termos().stream()
                    .map(x -> new TextoPreparado.Termo(x.palavra(), x.semAcento(), raizDe.get(x.semAcento()))).toList(),
                    t.paraModelo()));
        }
        return out;
    }

    private static List<TextoPreparado> concat(TextoPreparado q, List<TextoPreparado> cs) {
        List<TextoPreparado> todos = new ArrayList<>(cs);
        todos.add(q);
        return todos;
    }

    private static Set<String> raizes(TextoPreparado t) {
        Set<String> s = new HashSet<>();
        t.termos().forEach(x -> s.add(x.raiz()));
        return s;
    }

    static double idf(String raiz, Map<String, Integer> df, int n) {
        return Math.log((n + 1.0) / (df.getOrDefault(raiz, 0) + 1.0)) + 1;
    }

    private static Map<String, Double> vetor(TextoPreparado t, Map<String, Integer> df, int n) {
        Map<String, Double> v = new HashMap<>();
        t.termos().forEach(x -> v.merge(x.raiz(), 1.0, Double::sum));
        v.replaceAll((r, tf) -> tf * idf(r, df, n));
        return v;
    }

    static double cosseno(Map<String, Double> a, Map<String, Double> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        double prod = 0;
        for (Map.Entry<String, Double> e : a.entrySet()) {
            prod += e.getValue() * b.getOrDefault(e.getKey(), 0.0);
        }
        return prod / (norma(a) * norma(b));
    }

    private static double norma(Map<String, Double> v) {
        double s = 0;
        for (double x : v.values()) {
            s += x * x;
        }
        return Math.sqrt(s);
    }

    /** Trigramas de cada palavra, com as bordas marcadas (" ca", "cam", ..., "ra "). */
    static Set<String> trigramas(TextoPreparado t) {
        Set<String> s = new HashSet<>();
        for (TextoPreparado.Termo x : t.termos()) {
            String p = " " + x.semAcento() + " ";
            for (int i = 0; i + 3 <= p.length(); i++) {
                s.add(p.substring(i, i + 3));
            }
        }
        return s;
    }

    static double dice(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        int comum = 0;
        for (String x : a) {
            if (b.contains(x)) {
                comum++;
            }
        }
        return 2.0 * comum / (a.size() + b.size());
    }

    /** Palavras da ementa nova cuja raiz aparece na candidata, das mais raras às mais comuns. */
    private static List<String> emComum(TextoPreparado q, TextoPreparado c, Map<String, Integer> df, int n) {
        Set<String> rc = raizes(c);
        Map<String, String> palavraDaRaiz = new HashMap<>();
        for (TextoPreparado.Termo x : q.termos()) {
            if (rc.contains(x.raiz())) {
                palavraDaRaiz.putIfAbsent(x.raiz(), x.palavra());
            }
        }
        List<String> rs = new ArrayList<>(palavraDaRaiz.keySet());
        rs.sort(Comparator.comparingDouble((String r) -> -idf(r, df, n)).thenComparing(r -> r));
        Set<String> out = new LinkedHashSet<>();
        rs.forEach(r -> out.add(palavraDaRaiz.get(r)));
        return List.copyOf(out);
    }
}
