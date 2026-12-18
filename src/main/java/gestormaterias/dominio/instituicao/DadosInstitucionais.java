package gestormaterias.dominio.instituicao;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.selo.LogoDoSelo;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Dados da Câmara (§12, identidade institucional) e a escolha do que aparece no selo (§4).
 * Cada alteração gera um registro novo; as versões das matérias guardam o registro usado no
 * protocolo, para que a mudança não altere documentos já emitidos.
 *
 * @param nome obrigatório, ex.: "Câmara Municipal de Exemplo"
 * @param municipio opcional, sempre junto com a UF
 * @param cnpj opcional, guardado formatado
 * @param textoLivre opcional, só para o selo
 * @param noSelo campos opcionais que aparecem no selo (modelo Institucional)
 * @param logo opcional: logo no selo (modelos Institucional e Minimalista)
 */
public record DadosInstitucionais(String nome, String departamento, String municipio, String uf, String cnpj,
        String textoLivre, Set<CampoDoSelo> noSelo, LogoDoSelo logo) {

    /** Sem logo. */
    public DadosInstitucionais(String nome, String departamento, String municipio, String uf, String cnpj,
            String textoLivre, Set<CampoDoSelo> noSelo) {
        this(nome, departamento, municipio, uf, cnpj, textoLivre, noSelo, null);
    }

    public DadosInstitucionais comLogo(LogoDoSelo l) {
        return new DadosInstitucionais(nome, departamento, municipio, uf, cnpj, textoLivre, noSelo, l);
    }

    public static final int MAX_NOME = 120;
    public static final int MAX_MUNICIPIO = 80;
    public static final int MAX_TEXTO_LIVRE = 80;
    /** Unidades da federação (26 estados e o Distrito Federal). */
    public static final Set<String> UFS = Set.of("AC", "AL", "AM", "AP", "BA", "CE", "DF", "ES", "GO", "MA", "MG",
            "MS", "MT", "PA", "PB", "PE", "PI", "PR", "RJ", "RN", "RO", "RR", "RS", "SC", "SE", "SP", "TO");

    public DadosInstitucionais {
        nome = Textos.exigir(nome, "o nome da instituição", MAX_NOME);
        departamento = Textos.opcional(departamento, "o departamento", MAX_NOME);
        municipio = Textos.opcional(municipio, "o município", MAX_MUNICIPIO);
        uf = Textos.opcional(uf, "a UF", 2);
        if (uf != null) {
            uf = uf.toUpperCase(Locale.ROOT);
            if (!UFS.contains(uf)) {
                throw new ErroDeDominio("UF inválida: " + uf);
            }
        }
        if ((municipio == null) != (uf == null)) {
            throw new ErroDeDominio("informe o município e a UF juntos");
        }
        cnpj = Textos.limpar(cnpj) == null || Textos.limpar(cnpj).isEmpty() ? null : Cnpj.validar(cnpj);
        textoLivre = Textos.opcional(textoLivre, "o texto livre", MAX_TEXTO_LIVRE);
        Set<CampoDoSelo> campos = EnumSet.noneOf(CampoDoSelo.class);
        campos.addAll(Objects.requireNonNullElse(noSelo, Set.of()));
        for (CampoDoSelo c : campos) {
            if (valor(c, nome, departamento, municipio, uf, cnpj, textoLivre) == null) {
                throw new ErroDeDominio("o selo mostraria " + c.descricao() + ", mas o campo está vazio");
            }
        }
        noSelo = Set.copyOf(campos);
    }

    private String valor(CampoDoSelo c) {
        return valor(c, nome, departamento, municipio, uf, cnpj, textoLivre);
    }

    private static String valor(CampoDoSelo c, String nome, String departamento, String municipio, String uf,
            String cnpj, String textoLivre) {
        return switch (c) {
            case INSTITUICAO -> nome;
            case DEPARTAMENTO -> departamento;
            case MUNICIPIO -> municipio == null ? null : municipio + "/" + uf;
            case CNPJ -> cnpj == null ? null : "CNPJ " + cnpj;
            case TEXTO_LIVRE -> textoLivre;
        };
    }

    public boolean mostra(CampoDoSelo c) {
        return noSelo.contains(c);
    }

    /**
     * Linhas acima dos campos essenciais no selo Institucional: instituição; departamento;
     * município/UF, CNPJ e texto livre numa linha só. Campos não escolhidos ficam de fora.
     */
    public List<String> linhasDoSelo() {
        List<String> linhas = new ArrayList<>();
        if (mostra(CampoDoSelo.INSTITUICAO)) {
            linhas.add(nome);
        }
        if (mostra(CampoDoSelo.DEPARTAMENTO)) {
            linhas.add(departamento);
        }
        List<String> rodape = new ArrayList<>();
        for (CampoDoSelo c : List.of(CampoDoSelo.MUNICIPIO, CampoDoSelo.CNPJ, CampoDoSelo.TEXTO_LIVRE)) {
            if (mostra(c)) {
                rodape.add(valor(c));
            }
        }
        if (!rodape.isEmpty()) {
            linhas.add(String.join(" · ", rodape));
        }
        return List.copyOf(linhas);
    }

    /** Cabeçalho do comprovante: todos os dados preenchidos, menos o texto livre (que é do selo). */
    public List<String> linhasDoComprovante() {
        List<String> linhas = new ArrayList<>();
        linhas.add(nome);
        if (departamento != null) {
            linhas.add(departamento);
        }
        List<String> local = new ArrayList<>();
        if (municipio != null) {
            local.add(valor(CampoDoSelo.MUNICIPIO));
        }
        if (cnpj != null) {
            local.add(valor(CampoDoSelo.CNPJ));
        }
        if (!local.isEmpty()) {
            linhas.add(String.join(" - ", local));
        }
        return List.copyOf(linhas);
    }

    /** Para a auditoria e a tela. */
    public Map<String, String> descrever() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("instituição", nome);
        m.put("departamento", departamento);
        m.put("município/UF", valor(CampoDoSelo.MUNICIPIO));
        m.put("CNPJ", cnpj);
        m.put("texto livre do selo", textoLivre);
        m.put("campos no selo", camposNoSelo());
        m.put("logo no selo", logo == null ? null : logo.descricao());
        m.values().removeIf(Objects::isNull);
        return m;
    }

    public String camposNoSelo() {
        if (noSelo.isEmpty()) {
            return "nenhum (só os essenciais)";
        }
        StringBuilder b = new StringBuilder();
        for (CampoDoSelo c : CampoDoSelo.values()) {
            if (noSelo.contains(c)) {
                b.append(b.isEmpty() ? "" : ", ").append(c.descricao());
            }
        }
        return b.toString();
    }
}
