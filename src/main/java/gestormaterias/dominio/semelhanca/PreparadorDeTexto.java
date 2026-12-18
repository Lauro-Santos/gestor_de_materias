package gestormaterias.dominio.semelhanca;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prepara ementas para a comparação (§8, "normalização"): minúsculas, sem acentos, sem as
 * fórmulas que quase toda ementa repete e sem palavras sem conteúdo; cada palavra reduzida à
 * raiz ({@link Radical}).
 *
 * <p>REFERÊNCIA: as listas de fórmulas e de palavras sem conteúdo são uma proposta inicial, a
 * revisar com ementas reais da Câmara.
 */
public final class PreparadorDeTexto {
    private static final Pattern PALAVRA = Pattern.compile("[\\p{L}\\p{N}]+");
    private static final Locale PT_BR = Locale.of("pt", "BR");

    /** Fórmulas de ementa, sem acento; removidas como sequência de palavras. */
    static final List<List<String>> FORMULAS = List.of(
            "e da outras providencias", "e da outra providencia", "da outras providencias", "e outras providencias",
            "e da providencias", "outras providencias", "dispoe sobre", "dispoe acerca de", "no ambito do municipio",
            "no ambito municipal", "no ambito deste municipio", "deste municipio", "e adota outras providencias",
            "adota outras providencias").stream().map(f -> List.of(f.split(" "))).toList();

    /** Palavras sem conteúdo, sem acento. */
    static final Set<String> SEM_CONTEUDO = Set.copyOf(Arrays.asList((
            "a o as os um uma uns umas de da do das dos d em no na nos nas num numa ao aos a as pelo pela pelos pelas "
            + "por para pra com sem sob sobre entre ate apos desde contra perante e ou nem mas que se seu sua seus suas "
            + "este esta estes estas esse essa esses essas isto isso aquele aquela aqueles aquelas lhe lhes "
            + "qual quais cujo cuja cujos cujas como quando onde ja nao sim mais menos muito muita bem tambem ainda "
            + "outro outra outros outras ser sao foi fica ficam art artigo n no nº")
            .split(" ")));

    private final Radical radical;
    private final Map<String, String> raizes = new ConcurrentHashMap<>();

    public PreparadorDeTexto(Radical radical) {
        this.radical = Objects.requireNonNull(radical);
    }

    public TextoPreparado preparar(String texto) {
        List<String> palavras = new ArrayList<>();
        Matcher m = PALAVRA.matcher(Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFC)
                .toLowerCase(PT_BR));
        while (m.find()) {
            palavras.add(m.group());
        }
        List<String> semAcento = palavras.stream().map(PreparadorDeTexto::semAcento).toList();
        boolean[] formula = new boolean[palavras.size()];
        for (int i = 0; i < palavras.size(); i++) {
            for (List<String> f : FORMULAS) {
                if (i + f.size() <= palavras.size() && semAcento.subList(i, i + f.size()).equals(f)) {
                    Arrays.fill(formula, i, i + f.size(), true);
                }
            }
        }
        List<TextoPreparado.Termo> termos = new ArrayList<>();
        StringBuilder corrido = new StringBuilder();
        for (int i = 0; i < palavras.size(); i++) {
            if (formula[i]) {
                continue;
            }
            String p = palavras.get(i);
            corrido.append(corrido.isEmpty() ? "" : " ").append(p);
            String s = semAcento.get(i);
            if (SEM_CONTEUDO.contains(s) || (s.length() < 2 && !Character.isDigit(s.charAt(0)))) {
                continue;
            }
            String raiz = Character.isDigit(s.charAt(0)) ? s.replaceFirst("^0+(?=\\d)", "")
                    : raizes.computeIfAbsent(p, x -> semAcento(radical.raiz(x)));
            termos.add(new TextoPreparado.Termo(p, s, raiz.isEmpty() ? s : raiz));
        }
        return new TextoPreparado(termos, corrido.toString());
    }

    static String semAcento(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
