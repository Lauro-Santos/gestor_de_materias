package gestormaterias.infraestrutura.texto;

import gestormaterias.dominio.semelhanca.Radical;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.core.KeywordTokenizer;
import org.apache.lucene.analysis.pt.PortugueseStemFilter;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;

/**
 * Raiz das palavras pelo algoritmo RSLP (Removedor de Sufixos da Língua Portuguesa, Orengo e
 * Huyck, 2001), na implementação do Apache Lucene ({@code PortugueseStemFilter}). Recebe a
 * palavra em minúsculas, com acentos.
 */
public final class RadicalRslp implements Radical {
    private final Analyzer analisador = new Analyzer() {
        @Override
        protected TokenStreamComponents createComponents(String campo) {
            KeywordTokenizer palavra = new KeywordTokenizer();
            return new TokenStreamComponents(palavra, new PortugueseStemFilter(palavra));
        }
    };

    @Override
    public String raiz(String palavra) {
        try (TokenStream ts = analisador.tokenStream("ementa", palavra)) {
            CharTermAttribute termo = ts.addAttribute(CharTermAttribute.class);
            ts.reset();
            String r = ts.incrementToken() ? termo.toString() : palavra;
            ts.end();
            return r;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
