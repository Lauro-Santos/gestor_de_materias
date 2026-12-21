package gestormaterias.dominio.pesquisa;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Filtros combináveis da pesquisa avançada e dos relatórios (§11). Todos são opcionais; nulo ou
 * vazio quer dizer "sem esse filtro". A pesquisa olha a versão vigente de cada matéria.
 *
 * @param exercicio ano do exercício; nulo pesquisa todos
 * @param geralDe intervalo do número do protocolo geral (um número exato: os dois iguais)
 * @param materiaDe intervalo do número da matéria, dentro do tipo
 * @param tipoIds tipos de matéria
 * @param autorIds autores (os cadastros de autor são por exercício)
 * @param dataDe período pela data oficial, inclusive, no fuso institucional
 * @param palavras palavras da ementa, dos autores, do tipo ou da identificação; todas precisam
 *     aparecer, sem diferenciar acentos e maiúsculas; o começo de uma palavra basta
 * @param comCorrecao só corrigidas (true), só nunca corrigidas (false)
 * @param comAssinatura só com PDF original assinado (true), só sem (false)
 * @param protocoladoPor usuários que protocolaram (segundo a auditoria do protocolo)
 * @param textoIntegral palavras no texto do PDF original (pesquisa documental); mesmas regras de
 *     {@code palavras}. PDF digitalizado sem OCR não tem texto e não é encontrado por aqui
 */
public record FiltroDeMaterias(
        Integer exercicio,
        Integer geralDe,
        Integer geralAte,
        Integer materiaDe,
        Integer materiaAte,
        Set<String> tipoIds,
        Set<String> autorIds,
        LocalDate dataDe,
        LocalDate dataAte,
        String palavras,
        SituacaoNaPesquisa situacao,
        Boolean comCorrecao,
        Boolean comAssinatura,
        OrdemDaPesquisa ordem,
        Set<String> protocoladoPor,
        String textoIntegral) {

    public static final int MAX_PALAVRAS = 200;
    private static final Pattern PALAVRA = Pattern.compile("[\\p{L}\\p{N}]+");

    public FiltroDeMaterias {
        tipoIds = tipoIds == null ? Set.of() : Set.copyOf(tipoIds);
        autorIds = autorIds == null ? Set.of() : Set.copyOf(autorIds);
        protocoladoPor = protocoladoPor == null ? Set.of() : Set.copyOf(protocoladoPor);
        situacao = Objects.requireNonNullElse(situacao, SituacaoNaPesquisa.VIGENTES);
        palavras = Textos.opcional(palavras, "as palavras da pesquisa", MAX_PALAVRAS);
        if (palavras != null && !PALAVRA.matcher(palavras).find()) {
            throw new ErroDeDominio("as palavras da pesquisa precisam ter letras ou números");
        }
        textoIntegral = Textos.opcional(textoIntegral, "as palavras do texto do PDF", MAX_PALAVRAS);
        if (textoIntegral != null && !PALAVRA.matcher(textoIntegral).find()) {
            throw new ErroDeDominio("as palavras do texto do PDF precisam ter letras ou números");
        }
        ordem = Objects.requireNonNullElse(ordem, OrdemDaPesquisa.RECENTES_PRIMEIRO);
        if (ordem == OrdemDaPesquisa.RELEVANCIA && palavras == null && textoIntegral == null) {
            ordem = OrdemDaPesquisa.RECENTES_PRIMEIRO; // relevância só existe com palavras
        }
        intervalo(geralDe, geralAte, "do protocolo geral");
        intervalo(materiaDe, materiaAte, "da matéria");
        if (exercicio != null && (exercicio < 1900 || exercicio > 9999)) {
            throw new ErroDeDominio("exercício inválido: " + exercicio);
        }
        if (dataDe != null && dataAte != null && dataDe.isAfter(dataAte)) {
            throw new ErroDeDominio("o período começa depois de terminar");
        }
    }

    private static void intervalo(Integer de, Integer ate, String qual) {
        if ((de != null && de < 1) || (ate != null && ate < 1)) {
            throw new ErroDeDominio("o número " + qual + " deve ser positivo");
        }
        if (de != null && ate != null && de > ate) {
            throw new ErroDeDominio("o intervalo " + qual + " começa depois de terminar");
        }
    }

    /** Sem filtro nenhum: matérias protocoladas de todos os exercícios. */
    public static FiltroDeMaterias todas() {
        return new Construtor().montar();
    }

    public static FiltroDeMaterias doExercicio(int exercicio) {
        return new Construtor().exercicio(exercicio).montar();
    }

    public Construtor alterar() {
        return new Construtor(this);
    }

    public FiltroDeMaterias comSituacao(SituacaoNaPesquisa s) {
        return alterar().situacao(s).montar();
    }

    public FiltroDeMaterias comOrdem(OrdemDaPesquisa o) {
        return alterar().ordem(o).montar();
    }

    /**
     * Consulta para o índice textual (FTS5): cada palavra entre aspas, com "*" para aceitar o
     * começo da palavra, todas obrigatórias. Aspas e operadores digitados viram separadores, de
     * modo que nada do texto do usuário é interpretado como sintaxe.
     */
    public Optional<String> consultaTextual() {
        return consulta(palavras);
    }

    /** Consulta ao índice do texto dos PDFs, nas mesmas regras de {@link #consultaTextual()}. */
    public Optional<String> consultaDoTextoIntegral() {
        return consulta(textoIntegral);
    }

    /**
     * Consulta FTS5 das palavras digitadas: cada palavra entre aspas e como começo de palavra; o
     * texto nunca é interpretado como sintaxe. Vazio se não houver palavra.
     */
    public static Optional<String> consultaPorPalavras(String palavras) {
        Optional<String> c = consulta(palavras);
        return c.filter(q -> !q.isEmpty());
    }

    private static Optional<String> consulta(String palavras) {
        if (palavras == null) {
            return Optional.empty();
        }
        List<String> termos = new ArrayList<>();
        Matcher m = PALAVRA.matcher(palavras);
        while (m.find()) {
            termos.add("\"" + m.group() + "\"*");
        }
        return Optional.of(String.join(" ", termos));
    }

    /** Monta filtros campo a campo. */
    public static final class Construtor {
        private Integer exercicio, geralDe, geralAte, materiaDe, materiaAte;
        private Set<String> tipoIds = Set.of(), autorIds = Set.of(), protocoladoPor = Set.of();
        private LocalDate dataDe, dataAte;
        private String palavras, textoIntegral;
        private SituacaoNaPesquisa situacao;
        private Boolean comCorrecao, comAssinatura;
        private OrdemDaPesquisa ordem;

        public Construtor() {}

        Construtor(FiltroDeMaterias f) {
            exercicio = f.exercicio;
            geralDe = f.geralDe;
            geralAte = f.geralAte;
            materiaDe = f.materiaDe;
            materiaAte = f.materiaAte;
            tipoIds = f.tipoIds;
            autorIds = f.autorIds;
            dataDe = f.dataDe;
            dataAte = f.dataAte;
            palavras = f.palavras;
            situacao = f.situacao;
            comCorrecao = f.comCorrecao;
            comAssinatura = f.comAssinatura;
            ordem = f.ordem;
            protocoladoPor = f.protocoladoPor;
            textoIntegral = f.textoIntegral;
        }

        public Construtor exercicio(Integer v) { exercicio = v; return this; }
        public Construtor geral(Integer de, Integer ate) { geralDe = de; geralAte = ate; return this; }
        public Construtor materia(Integer de, Integer ate) { materiaDe = de; materiaAte = ate; return this; }
        public Construtor tipos(Set<String> v) { tipoIds = v; return this; }
        public Construtor autores(Set<String> v) { autorIds = v; return this; }
        public Construtor periodo(LocalDate de, LocalDate ate) { dataDe = de; dataAte = ate; return this; }
        public Construtor palavras(String v) { palavras = v; return this; }
        public Construtor textoIntegral(String v) { textoIntegral = v; return this; }
        public Construtor situacao(SituacaoNaPesquisa v) { situacao = v; return this; }
        public Construtor comCorrecao(Boolean v) { comCorrecao = v; return this; }
        public Construtor comAssinatura(Boolean v) { comAssinatura = v; return this; }
        public Construtor ordem(OrdemDaPesquisa v) { ordem = v; return this; }
        public Construtor protocoladoPor(Set<String> usuarioIds) { protocoladoPor = usuarioIds; return this; }

        public FiltroDeMaterias montar() {
            return new FiltroDeMaterias(exercicio, geralDe, geralAte, materiaDe, materiaAte, tipoIds, autorIds,
                    dataDe, dataAte, palavras, situacao, comCorrecao, comAssinatura, ordem, protocoladoPor,
                    textoIntegral);
        }
    }
}
