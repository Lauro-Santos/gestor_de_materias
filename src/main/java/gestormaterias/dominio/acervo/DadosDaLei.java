package gestormaterias.dominio.acervo;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.net.URI;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

/**
 * O que a pessoa informa sobre uma lei (§9): cadastro manual ou linha de planilha. A identidade
 * da lei é jurisdição + tipo normativo + número + ano.
 *
 * @param jurisdicao ex.: "Município de Vila Serena (SP)"
 * @param publicacao data de publicação, se informada
 * @param notaDaSituacao detalhe da situação, ex.: "revogada pela Lei nº 50/2020"
 * @param link endereço da lei no portal oficial (http ou https), se houver
 */
public record DadosDaLei(String jurisdicao, TipoNormativo tipo, int numero, int ano, String ementa,
        LocalDate publicacao, SituacaoDaLei situacao, String notaDaSituacao, String link) {
    public static final int MAX_JURISDICAO = 120;
    public static final int MAX_EMENTA = 4000;
    public static final int MAX_NOTA = 500;
    public static final int MAX_LINK = 1000;
    public static final int ANO_MINIMO = 1800;
    public static final int ANO_MAXIMO = 2999;

    public DadosDaLei {
        jurisdicao = Textos.exigir(jurisdicao, "jurisdição", MAX_JURISDICAO);
        Objects.requireNonNull(tipo, "tipo normativo");
        if (numero <= 0) {
            throw new ErroDeDominio("o número da lei deve ser positivo");
        }
        if (ano < ANO_MINIMO || ano > ANO_MAXIMO) {
            throw new ErroDeDominio("ano da lei inválido: " + ano);
        }
        ementa = Textos.exigir(ementa, "ementa da lei", MAX_EMENTA);
        situacao = situacao == null ? SituacaoDaLei.DESCONHECIDA : situacao;
        notaDaSituacao = Textos.opcional(notaDaSituacao, "observação da situação", MAX_NOTA);
        link = validarLink(Textos.opcional(link, "link", MAX_LINK));
    }

    private static String validarLink(String link) {
        if (link == null) {
            return null;
        }
        try {
            URI u = new URI(link);
            String esquema = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            if ((esquema.equals("http") || esquema.equals("https")) && u.getHost() != null) {
                return link;
            }
        } catch (java.net.URISyntaxException e) {
            // cai na mensagem abaixo
        }
        throw new ErroDeDominio("o link deve ser um endereço http:// ou https:// completo");
    }

    /** "Lei Complementar nº 12/2020". */
    public String identificacao() {
        return tipo.nome() + " nº " + numero + "/" + ano;
    }

    /** Chave de identidade, sem diferenciar acentos e maiúsculas na jurisdição. */
    public String chave() {
        return chaveDaJurisdicao(jurisdicao) + "|" + tipo.name() + "|" + numero + "|" + ano;
    }

    public static String chaveDaJurisdicao(String jurisdicao) {
        return Textos.chave(jurisdicao);
    }
}
