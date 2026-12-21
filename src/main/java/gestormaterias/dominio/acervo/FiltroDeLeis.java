package gestormaterias.dominio.acervo;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import java.util.Optional;

/**
 * Pesquisa no acervo de leis (§9, §11). Tudo opcional; sem nada, lista o acervo inteiro, das
 * leis mais novas para as mais antigas.
 *
 * @param palavras procuradas na identificação, na ementa e, com {@code tambemNoTexto}, no texto
 *     do PDF da lei (sem diferenciar acentos e maiúsculas; começo de palavra vale)
 */
public record FiltroDeLeis(String palavras, boolean tambemNoTexto, TipoNormativo tipo, Integer numero, Integer anoDe,
        Integer anoAte, SituacaoDaLei situacao) {
    public static final FiltroDeLeis TODAS = new FiltroDeLeis(null, false, null, null, null, null, null);

    public FiltroDeLeis {
        palavras = Textos.opcional(palavras, "palavras", 500);
        if (anoDe != null && anoAte != null && anoDe > anoAte) {
            throw new ErroDeDominio("o ano inicial é maior que o final");
        }
    }

    public static FiltroDeLeis palavras(String palavras) {
        return new FiltroDeLeis(palavras, true, null, null, null, null, null);
    }

    /** Consulta FTS5 segura das palavras, se houver alguma. */
    public Optional<String> consulta() {
        return FiltroDeMaterias.consultaPorPalavras(palavras);
    }
}
