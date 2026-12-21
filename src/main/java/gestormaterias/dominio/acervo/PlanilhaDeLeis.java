package gestormaterias.dominio.acervo;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interpreta as linhas de uma planilha de leis (§9, importação). A primeira linha não vazia é o
 * cabeçalho; as colunas são reconhecidas pelo nome, em qualquer ordem, sem diferenciar acentos e
 * maiúsculas. Obrigatórias: tipo, número, ano e ementa. Opcionais: publicação, situação,
 * observação, link e jurisdição (sem ela, vale a jurisdição padrão, da Câmara). Colunas não
 * reconhecidas são ignoradas e informadas.
 *
 * <p>Nada é adivinhado: um valor que não se entende vira erro naquela linha, que não é importada.
 */
public final class PlanilhaDeLeis {
    public static final int MAXIMO_DE_LINHAS = 20_000;

    /** Colunas reconhecidas. */
    public enum Coluna {
        TIPO("tipo", "tipo normativo", "especie", "especie normativa"),
        NUMERO("numero", "no", "n", "num", "numero da lei"),
        ANO("ano"),
        EMENTA("ementa"),
        PUBLICACAO("publicacao", "data de publicacao", "data da publicacao", "data"),
        SITUACAO("situacao"),
        NOTA("observacao", "observacoes", "observacao da situacao", "nota"),
        LINK("link", "url", "endereco"),
        JURISDICAO("jurisdicao");

        private final List<String> nomes;

        Coluna(String... nomes) {
            this.nomes = List.of(nomes);
        }

        static Coluna reconhecer(String cabecalho) {
            String k = Textos.chave(cabecalho);
            if (k == null) {
                return null;
            }
            k = k.replaceAll("[.:º°]+", "").replaceAll("\\s+", " ").strip();
            for (Coluna c : values()) {
                if (c.nomes.contains(k)) {
                    return c;
                }
            }
            return null;
        }
    }

    /**
     * Uma linha da planilha.
     *
     * @param linha número da linha na planilha (a do cabeçalho conta), para a pessoa achar
     * @param dados os dados lidos, ou {@code null} se houve erro
     */
    public record Linha(int linha, DadosDaLei dados, String erro) {}

    /** @param ignoradas cabeçalhos de colunas não reconhecidas */
    public record Leitura(List<Linha> linhas, List<String> ignoradas) {
        public Leitura {
            linhas = List.copyOf(linhas);
            ignoradas = List.copyOf(ignoradas);
        }
    }

    private static final Pattern NUMERO_COM_ANO = Pattern.compile("(\\d[\\d.]*)\\s*/\\s*(\\d{4})");
    private static final Pattern SO_NUMERO = Pattern.compile("\\d[\\d.]*");
    private static final List<DateTimeFormatter> DATAS = List.of(
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-M-d").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d-M-uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d.M.uuuu").withResolverStyle(ResolverStyle.STRICT));

    private PlanilhaDeLeis() {}

    /** @param jurisdicaoPadrao usada quando não há coluna de jurisdição ou ela está vazia; pode ser nula */
    public static Leitura interpretar(List<List<String>> linhas, String jurisdicaoPadrao) {
        int inicio = 0;
        while (inicio < linhas.size() && vazia(linhas.get(inicio))) {
            inicio++;
        }
        if (inicio == linhas.size()) {
            throw new ErroDeDominio("a planilha está vazia");
        }
        if (linhas.size() - inicio - 1 > MAXIMO_DE_LINHAS) {
            throw new ErroDeDominio("a planilha passa de " + MAXIMO_DE_LINHAS + " linhas; divida-a em partes");
        }
        Map<Coluna, Integer> colunas = new EnumMap<>(Coluna.class);
        List<String> ignoradas = new ArrayList<>();
        List<String> cab = linhas.get(inicio);
        for (int i = 0; i < cab.size(); i++) {
            String nome = Textos.limpar(cab.get(i));
            if (nome == null || nome.isEmpty()) {
                continue;
            }
            Coluna c = Coluna.reconhecer(nome);
            if (c == null || colunas.containsKey(c)) {
                ignoradas.add(nome);
            } else {
                colunas.put(c, i);
            }
        }
        List<String> faltam = new ArrayList<>();
        for (Coluna c : List.of(Coluna.TIPO, Coluna.NUMERO, Coluna.ANO, Coluna.EMENTA)) {
            if (!colunas.containsKey(c)) {
                faltam.add(c.nomes.get(0));
            }
        }
        if (faltam.size() == 1 && faltam.get(0).equals("ano")) {
            faltam.clear(); // aceita "12/2020" na coluna do número
        }
        if (!faltam.isEmpty()) {
            throw new ErroDeDominio("faltam colunas obrigatórias no cabeçalho: " + String.join(", ", faltam)
                    + " (a primeira linha deve ter os nomes das colunas: tipo, número, ano, ementa...)");
        }
        List<Linha> resultado = new ArrayList<>();
        for (int i = inicio + 1; i < linhas.size(); i++) {
            List<String> l = linhas.get(i);
            if (vazia(l)) {
                continue;
            }
            int numeroDaLinha = i + 1;
            try {
                resultado.add(new Linha(numeroDaLinha, ler(l, colunas, jurisdicaoPadrao), null));
            } catch (ErroDeDominio e) {
                resultado.add(new Linha(numeroDaLinha, null, e.getMessage()));
            }
        }
        return new Leitura(resultado, ignoradas);
    }

    private static DadosDaLei ler(List<String> l, Map<Coluna, Integer> colunas, String jurisdicaoPadrao) {
        Map<Coluna, String> v = new LinkedHashMap<>();
        for (Map.Entry<Coluna, Integer> e : colunas.entrySet()) {
            String s = e.getValue() < l.size() ? Textos.limpar(l.get(e.getValue())) : null;
            v.put(e.getKey(), s == null || s.isEmpty() ? null : s);
        }
        String tipoTexto = v.get(Coluna.TIPO);
        if (tipoTexto == null) {
            throw new ErroDeDominio("tipo vazio");
        }
        TipoNormativo tipo = TipoNormativo.reconhecer(tipoTexto)
                .orElseThrow(() -> new ErroDeDominio("tipo não reconhecido: \"" + tipoTexto + "\""));
        String numeroTexto = v.get(Coluna.NUMERO);
        if (numeroTexto == null) {
            throw new ErroDeDominio("número vazio");
        }
        Integer anoDoNumero = null;
        int numero;
        Matcher m = NUMERO_COM_ANO.matcher(numeroTexto);
        if (m.matches()) {
            numero = inteiro(m.group(1), "número");
            anoDoNumero = Integer.parseInt(m.group(2));
        } else if (SO_NUMERO.matcher(numeroTexto).matches()) {
            numero = inteiro(numeroTexto, "número");
        } else {
            throw new ErroDeDominio("número não reconhecido: \"" + numeroTexto + "\"");
        }
        String anoTexto = v.get(Coluna.ANO);
        Integer ano = anoTexto == null ? anoDoNumero : inteiro(anoTexto, "ano");
        if (ano == null) {
            throw new ErroDeDominio("ano vazio");
        }
        if (anoDoNumero != null && !anoDoNumero.equals(ano)) {
            throw new ErroDeDominio("o ano do número (" + anoDoNumero + ") é diferente da coluna ano (" + ano + ")");
        }
        String situacaoTexto = v.get(Coluna.SITUACAO);
        SituacaoDaLei situacao = SituacaoDaLei.reconhecer(situacaoTexto)
                .orElseThrow(() -> new ErroDeDominio("situação não reconhecida: \"" + situacaoTexto
                        + "\" (use vigente, revogada, revogada em parte ou deixe vazio)"));
        String jurisdicao = v.get(Coluna.JURISDICAO) != null ? v.get(Coluna.JURISDICAO) : jurisdicaoPadrao;
        if (jurisdicao == null) {
            throw new ErroDeDominio("jurisdição vazia (informe-a na planilha ou o município nos Dados da Câmara)");
        }
        return new DadosDaLei(jurisdicao, tipo, numero, ano, v.get(Coluna.EMENTA), data(v.get(Coluna.PUBLICACAO)),
                situacao, v.get(Coluna.NOTA), v.get(Coluna.LINK));
    }

    private static int inteiro(String s, String campo) {
        String digitos = s.replace(".", "");
        if (s.endsWith(".0")) { // número de planilha lido como decimal
            digitos = s.substring(0, s.length() - 2).replace(".", "");
        }
        if (!digitos.matches("\\d{1,9}")) {
            throw new ErroDeDominio(campo + " não reconhecido: \"" + s + "\"");
        }
        return Integer.parseInt(digitos);
    }

    /** Data em dd/mm/aaaa (ou aaaa-mm-dd); vazio é sem data. */
    public static LocalDate data(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        for (DateTimeFormatter f : DATAS) {
            try {
                return LocalDate.parse(s.strip(), f);
            } catch (DateTimeParseException e) {
                // tenta o próximo formato
            }
        }
        throw new ErroDeDominio("data não reconhecida: \"" + s + "\" (use dd/mm/aaaa)");
    }

    private static boolean vazia(List<String> l) {
        return l.stream().allMatch(s -> s == null || s.isBlank());
    }
}
