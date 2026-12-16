package gestormaterias.dominio.selo;

import gestormaterias.dominio.ErroDeDominio;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Selo de uma matéria (§4): modelo, posição aplicada a todas as páginas (definida a partir da
 * primeira) e ajustes individuais de páginas específicas. Guardado em cada versão, para que a
 * configuração histórica não se perca.
 */
public record ConfiguracaoDoSelo(ModeloDeSelo modelo, PosicaoDoSelo padrao, SortedMap<Integer, PosicaoDoSelo> ajustes) {

    public static final ConfiguracaoDoSelo PADRAO =
            new ConfiguracaoDoSelo(ModeloDeSelo.INSTITUCIONAL, PosicaoDoSelo.PADRAO, new TreeMap<>());

    public ConfiguracaoDoSelo {
        Objects.requireNonNull(modelo, "modelo");
        Objects.requireNonNull(padrao, "padrao");
        TreeMap<Integer, PosicaoDoSelo> copia = new TreeMap<>();
        for (Map.Entry<Integer, PosicaoDoSelo> e : (ajustes == null ? Map.<Integer, PosicaoDoSelo>of() : ajustes).entrySet()) {
            if (e.getKey() == null || e.getKey() < 1) {
                throw new ErroDeDominio("número de página inválido no ajuste do selo");
            }
            if (!Objects.requireNonNull(e.getValue()).equals(padrao)) {
                copia.put(e.getKey(), e.getValue()); // ajuste igual ao padrão não é ajuste
            }
        }
        ajustes = java.util.Collections.unmodifiableSortedMap(copia);
    }

    public PosicaoDoSelo posicaoDaPagina(int pagina) {
        return ajustes.getOrDefault(pagina, padrao);
    }

    public ConfiguracaoDoSelo comModelo(ModeloDeSelo m) {
        return new ConfiguracaoDoSelo(m, padrao, ajustes);
    }

    /** Muda a posição de todas as páginas; ajustes individuais são mantidos. */
    public ConfiguracaoDoSelo comPadrao(PosicaoDoSelo p) {
        return new ConfiguracaoDoSelo(modelo, p, ajustes);
    }

    public ConfiguracaoDoSelo comAjuste(int pagina, PosicaoDoSelo p) {
        TreeMap<Integer, PosicaoDoSelo> a = new TreeMap<>(ajustes);
        a.put(pagina, p);
        return new ConfiguracaoDoSelo(modelo, padrao, a);
    }

    /** Volta a página ao padrão (RF057, restauração). */
    public ConfiguracaoDoSelo semAjuste(int pagina) {
        TreeMap<Integer, PosicaoDoSelo> a = new TreeMap<>(ajustes);
        a.remove(pagina);
        return new ConfiguracaoDoSelo(modelo, padrao, a);
    }

    public ConfiguracaoDoSelo semAjustes() {
        return new ConfiguracaoDoSelo(modelo, padrao, new TreeMap<>());
    }

    /** Ajustes não podem citar página que o PDF não tem. */
    public void exigirPaginas(int paginas) {
        if (!ajustes.isEmpty() && ajustes.lastKey() > paginas) {
            throw new ErroDeDominio("o selo tem ajuste para a página " + ajustes.lastKey()
                    + ", mas o PDF tem " + paginas + (paginas == 1 ? " página" : " páginas"));
        }
    }

    public boolean mesmaPosicao(ConfiguracaoDoSelo outra) {
        return padrao.equals(outra.padrao) && ajustes.equals(outra.ajustes);
    }

    /** Ex.: "Institucional; todas as páginas: célula 3 (...); página 2: célula 7 (...)". */
    public String descricao() {
        StringBuilder b = new StringBuilder(modelo.descricao()).append("; todas as páginas: ").append(padrao.descricao());
        ajustes.forEach((pg, p) -> b.append("; página ").append(pg).append(": ").append(p.descricao()));
        return b.toString();
    }

    /** Forma de guardar: "INSTITUCIONAL|3:0:100|2=7:90:100,5=1:0:80". */
    public String codigo() {
        StringBuilder b = new StringBuilder(modelo.name()).append('|').append(padrao.codigo()).append('|');
        StringBuilder a = new StringBuilder();
        ajustes.forEach((pg, p) -> a.append(a.isEmpty() ? "" : ",").append(pg).append('=').append(p.codigo()));
        return b.append(a).toString();
    }

    public static ConfiguracaoDoSelo ler(String codigo) {
        String[] partes = codigo.split("\\|", -1);
        if (partes.length != 3) {
            throw new IllegalArgumentException("configuração de selo inválida: " + codigo);
        }
        TreeMap<Integer, PosicaoDoSelo> ajustes = new TreeMap<>();
        if (!partes[2].isEmpty()) {
            for (String item : partes[2].split(",")) {
                String[] kv = item.split("=");
                ajustes.put(Integer.parseInt(kv[0]), PosicaoDoSelo.ler(kv[1]));
            }
        }
        return new ConfiguracaoDoSelo(ModeloDeSelo.valueOf(partes[0]), PosicaoDoSelo.ler(partes[1]), ajustes);
    }
}
