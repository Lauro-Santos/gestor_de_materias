package gestormaterias.aplicacao.semelhanca;

import gestormaterias.aplicacao.portas.ModeloDeVetores;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.semelhanca.MetodoDeComparacao;
import gestormaterias.dominio.semelhanca.PreparadorDeTexto;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Comparação por significado (§8, "similaridade semântica"): cosseno entre os vetores que o modelo
 * de IA dá a cada ementa. O modelo lê a frase inteira, só sem as fórmulas de toda ementa ("dispõe
 * sobre", "dá outras providências"), que aproximariam ementas de assuntos diferentes.
 *
 * <p>Os vetores ficam guardados no banco por modelo e texto ({@link
 * gestormaterias.aplicacao.portas.RepositorioDeVetores}); o modelo roda fora de transação, porque
 * pode ser lento. Cosseno negativo conta como zero. REFERÊNCIA: a nota é o cosseno puro, sem
 * calibração; calibrar com ementas reais antes de usar.
 */
public final class ComparacaoSemantica implements MetodoDeComparacao {
    public static final String ID = "semantico";

    private final ModeloDeVetores modelo;
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final PreparadorDeTexto preparador;

    public ComparacaoSemantica(ModeloDeVetores modelo, UnidadeDeTrabalho uow, Relogio relogio,
            PreparadorDeTexto preparador) {
        this.modelo = Objects.requireNonNull(modelo);
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.preparador = Objects.requireNonNull(preparador);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String descricao() {
        return "por significado";
    }

    @Override
    public List<Nota> comparar(String ementa, List<String> candidatas) {
        List<String> textos = new ArrayList<>();
        textos.add(preparador.preparar(ementa).paraModelo());
        candidatas.forEach(c -> textos.add(preparador.preparar(c).paraModelo()));
        Map<String, String> hashes = new LinkedHashMap<>(); // texto → hash
        textos.forEach(t -> hashes.putIfAbsent(t, sha256(t)));
        String m = modelo.id();
        Map<String, float[]> guardados = uow.ler(r -> r.vetores().buscar(m, hashes.values()));
        List<String> faltam = hashes.entrySet().stream().filter(e -> !guardados.containsKey(e.getValue()))
                .map(Map.Entry::getKey).toList();
        Map<String, float[]> porHash = new LinkedHashMap<>(guardados);
        if (!faltam.isEmpty()) {
            List<float[]> novos = modelo.vetores(faltam);
            uow.executar(r -> {
                for (int i = 0; i < faltam.size(); i++) {
                    r.vetores().guardar(m, hashes.get(faltam.get(i)), novos.get(i), relogio.agora());
                }
                return null;
            });
            for (int i = 0; i < faltam.size(); i++) {
                porHash.put(hashes.get(faltam.get(i)), novos.get(i));
            }
        }
        float[] q = porHash.get(hashes.get(textos.getFirst()));
        List<Nota> notas = new ArrayList<>(candidatas.size());
        for (int i = 1; i < textos.size(); i++) {
            double cos = cosseno(q, porHash.get(hashes.get(textos.get(i))));
            notas.add(new Nota(Math.max(0, Math.min(1, cos)), List.of()));
        }
        return notas;
    }

    static double cosseno(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalStateException("vetores de tamanhos diferentes: " + a.length + " e " + b.length);
        }
        double p = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            p += (double) a[i] * b[i];
            na += (double) a[i] * a[i];
            nb += (double) b[i] * b[i];
        }
        return na == 0 || nb == 0 ? 0 : p / Math.sqrt(na * nb);
    }

    static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
