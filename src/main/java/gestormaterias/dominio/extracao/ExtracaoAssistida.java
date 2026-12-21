package gestormaterias.dominio.extracao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extração assistida (§3, RF030–035): a partir do texto do PDF (o próprio ou o do OCR), sugere
 * tipo, ementa e autores para a pessoa conferir. Regras simples, no próprio computador, sem IA
 * (REFERÊNCIA). Não inventa dados: tipo e autores só entre os cadastrados e ativos, com o trecho
 * onde foram achados; a ementa é um trecho do próprio texto. Nada é gravado sem confirmação.
 *
 * <p>Regras:
 * <ul>
 *   <li><b>Tipo</b>: o nome de um tipo cadastrado no começo do documento (primeiros
 *       {@value #INICIO} caracteres), o mais cedo; empatados, o nome mais longo ("Projeto de Lei
 *       Complementar" antes de "Projeto de Lei"). Sem nome, a sigla seguida de número ("PL 12",
 *       "REQ. nº 3").
 *   <li><b>Ementa</b>: o texto depois de "Ementa:", se houver; senão, a primeira linha do começo
 *       do documento que começa com verbo usual de ementa ("Dispõe sobre", "Institui", "Requer"…),
 *       com as linhas seguintes até o ponto final, até {@value #MAX_LINHAS_DA_EMENTA} linhas, parando
 *       antes de "Art.", de fórmulas como "A Câmara Municipal" e de "Justificativa".
 *   <li><b>Autores</b>: autores cadastrados cujo nome aparece no texto, com ou sem o título
 *       ("Vereadora Ana Lima" ou "Ana Lima"), na ordem em que aparecem. Nomes depois de "Vereador"
 *       ou "Vereadora" que não batem com nenhum cadastro são só avisados, nunca cadastrados.
 * </ul>
 */
public final class ExtracaoAssistida {
    static final int INICIO = 1500;
    static final int MAX_LINHAS_DA_EMENTA = 8;
    static final int MAX_EMENTA = 1500;
    static final int MAX_LINHAS_PROCURADAS = 60;
    static final int MAX_NAO_CADASTRADOS = 10;

    public record TipoConhecido(String id, String nome, String sigla) {
        public TipoConhecido {
            Objects.requireNonNull(id);
            Objects.requireNonNull(nome);
        }
    }

    public record AutorConhecido(String id, String nome) {
        public AutorConhecido {
            Objects.requireNonNull(id);
            Objects.requireNonNull(nome);
        }
    }

    public enum Campo {
        TIPO("tipo"), EMENTA("ementa"), AUTORES("autores");

        private final String descricao;

        Campo(String descricao) {
            this.descricao = descricao;
        }

        public String descricao() {
            return descricao;
        }
    }

    /** Cadastro achado no texto e o trecho em que apareceu. */
    public record Achado(String id, String nome, String trecho) {}

    /**
     * @param numeroNoPdf número que o próprio PDF traz ("nº 12/2026"): só um aviso, porque o número
     *     é sempre atribuído pelo sistema
     * @param ausentes campos que o texto não permitiu sugerir
     */
    public record Sugestao(Optional<Achado> tipo, Optional<String> ementa, List<Achado> autores,
            List<String> nomesNaoCadastrados, Optional<String> numeroNoPdf, Set<Campo> ausentes) {
        public Sugestao {
            autores = List.copyOf(autores);
            nomesNaoCadastrados = List.copyOf(nomesNaoCadastrados);
            ausentes = Set.copyOf(ausentes);
        }
    }

    private ExtracaoAssistida() {}

    private static final Pattern VERBOS = Pattern.compile("^(dispoe|institui|denomina|autoriza|altera|acrescenta|revoga"
            + "|cria|concede|declara|estabelece|proibe|regulamenta|requer|solicita|indica|fixa|reajusta|aprova"
            + "|ratifica|homologa|inclui|determina|assegura|obriga|torna|modifica|dispensa|isenta|suspende"
            + "|reconhece|confere|outorga|da denominacao|da nova redacao)\\b");
    private static final Pattern PARADAS = Pattern.compile("^(art\\.?\\s*\\d|artigo\\s+\\d|a camara municipal|o prefeito"
            + "|a prefeita|a mesa|o presidente|a presidente|justificativa|justificacao|senhor presidente|senhora presidente"
            + "|sr\\.? presidente|sra\\.? presidente|excelentissim|sala das sessoes|plenario|paragrafo unico|§)");
    private static final Pattern ROTULO = Pattern.compile("^ementa\\s*[:\\-–—]\\s*");
    private static final Pattern TITULOS = Pattern.compile(
            "^(vereadora|vereador|ver\\.|vera\\.|dra\\.|dr\\.|profa\\.|prof\\.|professora|professor|sra\\.|sr\\.)\\s+");
    private static final Pattern NUMERO = Pattern.compile("(?i)\\bn[º°o.]{1,2}\\s*(\\d{1,6})\\s*/\\s*(\\d{4})\\b");
    private static final String MAIUSCULA = "[A-ZÁÉÍÓÚÂÊÔÃÕÇÀÜ]";
    // Nome na mesma linha (espaços e tabulações, nunca quebra de linha).
    private static final Pattern NOME_DE_VEREADOR = Pattern.compile("(?:\\b[Vv]ereadora?|\\bVEREADORA?)[ \\t]+("
            + MAIUSCULA + "[\\p{L}'´-]+(?:[ \\t]+(?:(?:d[aeo]s?|D[AEO]S?|e|E)[ \\t]+)?" + MAIUSCULA + "[\\p{L}'´-]+){1,5})");

    public static Sugestao extrair(String texto, List<TipoConhecido> tipos, List<AutorConhecido> autores) {
        String t = texto == null ? "" : texto;
        TextoDobrado d = new TextoDobrado(t);
        Optional<Achado> tipo = tipo(d, tipos);
        Optional<String> ementa = ementa(t);
        List<Achado> achados = autores(d, autores);
        List<String> outros = naoCadastrados(t, autores);
        Matcher n = NUMERO.matcher(t.substring(0, Math.min(t.length(), INICIO)));
        Optional<String> numero = n.find() ? Optional.of("nº " + n.group(1) + "/" + n.group(2)) : Optional.empty();
        Set<Campo> ausentes = EnumSet.noneOf(Campo.class);
        if (tipo.isEmpty()) {
            ausentes.add(Campo.TIPO);
        }
        if (ementa.isEmpty()) {
            ausentes.add(Campo.EMENTA);
        }
        if (achados.isEmpty()) {
            ausentes.add(Campo.AUTORES);
        }
        return new Sugestao(tipo, ementa, achados, outros, numero, ausentes);
    }

    // ------------------------------------------------------------------ tipo

    private static Optional<Achado> tipo(TextoDobrado d, List<TipoConhecido> tipos) {
        Achado melhor = null;
        int pos = Integer.MAX_VALUE;
        int tamanho = 0;
        for (TipoConhecido tp : tipos) {
            String nome = TextoDobrado.dobrar(tp.nome());
            int i = d.palavra(nome, 0, INICIO);
            if (i >= 0 && (i < pos || (i == pos && nome.length() > tamanho))) {
                pos = i;
                tamanho = nome.length();
                melhor = new Achado(tp.id(), tp.nome(), d.trecho(i, nome.length()));
            }
        }
        if (melhor != null) {
            return Optional.of(melhor);
        }
        for (TipoConhecido tp : tipos) {
            if (tp.sigla() == null || tp.sigla().strip().length() < 2) {
                continue;
            }
            String sigla = Pattern.quote(TextoDobrado.dobrar(tp.sigla()));
            Matcher m = Pattern.compile("(?<![\\p{L}\\p{N}])" + sigla + "\\.?\\s*(n[º°o.]{0,2}\\s*)?\\d")
                    .matcher(d.dobrado.substring(0, Math.min(d.dobrado.length(), INICIO)));
            if (m.find() && m.start() < pos) {
                pos = m.start();
                melhor = new Achado(tp.id(), tp.nome(), d.trecho(m.start(), m.end() - m.start()));
            }
        }
        return Optional.ofNullable(melhor);
    }

    // ------------------------------------------------------------------ ementa

    private static Optional<String> ementa(String texto) {
        String[] linhas = texto.split("\\R");
        int procuradas = Math.min(linhas.length, MAX_LINHAS_PROCURADAS);
        for (int i = 0; i < procuradas; i++) {
            Matcher r = ROTULO.matcher(TextoDobrado.dobrar(linhas[i]));
            if (r.find()) {
                String resto = linhas[i].strip();
                int corte = resto.indexOf(':') >= 0 ? resto.indexOf(':') + 1 : r.end();
                return juntar(linhas, i, resto.substring(Math.min(corte, resto.length())).strip());
            }
        }
        for (int i = 0; i < procuradas; i++) {
            String dob = TextoDobrado.dobrar(linhas[i]);
            if (VERBOS.matcher(dob).find()) {
                return juntar(linhas, i, linhas[i].strip());
            }
        }
        return Optional.empty();
    }

    /** A partir da linha {@code i} (já com o primeiro pedaço), junta as seguintes até o ponto final. */
    private static Optional<String> juntar(String[] linhas, int i, String primeiro) {
        StringBuilder sb = new StringBuilder(primeiro);
        int usadas = primeiro.isEmpty() ? 0 : 1;
        int j = i + 1;
        while (!terminaFrase(sb) && j < linhas.length && usadas < MAX_LINHAS_DA_EMENTA) {
            String l = linhas[j].strip();
            if (l.isEmpty()) {
                if (usadas > 0) {
                    break;
                }
                j++;
                continue;
            }
            if (PARADAS.matcher(TextoDobrado.dobrar(l)).find()) {
                break;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(l);
            usadas++;
            j++;
        }
        String e = sb.toString().replaceAll("\\s+", " ").strip();
        if (e.length() > MAX_EMENTA) {
            e = e.substring(0, MAX_EMENTA).strip();
        }
        return e.length() < 10 ? Optional.empty() : Optional.of(e);
    }

    private static boolean terminaFrase(CharSequence s) {
        String t = s.toString().strip();
        return t.endsWith(".");
    }

    // ------------------------------------------------------------------ autores

    private static List<String> formas(String nome) {
        String completo = TextoDobrado.dobrar(nome);
        List<String> r = new ArrayList<>(List.of(completo));
        Matcher m = TITULOS.matcher(completo);
        if (m.find()) {
            String sem = completo.substring(m.end()).strip();
            if (sem.split(" ").length >= 2 && sem.length() >= 6) {
                r.add(sem);
            }
        }
        return r;
    }

    private static List<Achado> autores(TextoDobrado d, List<AutorConhecido> autores) {
        record Pos(int pos, Achado achado) {}
        List<Pos> r = new ArrayList<>();
        for (AutorConhecido a : autores) {
            int melhor = -1;
            int tam = 0;
            for (String f : formas(a.nome())) {
                if (f.length() < 4) {
                    continue;
                }
                int i = d.palavra(f, 0, Integer.MAX_VALUE);
                if (i >= 0 && (melhor < 0 || i < melhor)) {
                    melhor = i;
                    tam = f.length();
                }
            }
            if (melhor >= 0) {
                r.add(new Pos(melhor, new Achado(a.id(), a.nome(), d.trecho(melhor, tam))));
            }
        }
        r.sort(Comparator.comparingInt(Pos::pos));
        return r.stream().map(Pos::achado).toList();
    }

    private static List<String> naoCadastrados(String texto, List<AutorConhecido> autores) {
        List<String> conhecidos = autores.stream().flatMap(a -> formas(a.nome()).stream()).toList();
        Map<String, String> r = new LinkedHashMap<>();
        Matcher m = NOME_DE_VEREADOR.matcher(texto);
        while (m.find() && r.size() < MAX_NAO_CADASTRADOS) {
            String nome = m.group(1).replaceAll("\\s+", " ").strip();
            String dob = TextoDobrado.dobrar(nome);
            boolean conhecido = conhecidos.stream().anyMatch(c -> c.contains(dob) || dob.contains(c));
            if (!conhecido) {
                r.putIfAbsent(dob, nome);
            }
        }
        return List.copyOf(r.values());
    }
}
