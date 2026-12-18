package gestormaterias.dominio.selo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Texto do selo: os campos essenciais (§4), protocolo geral e identificação da matéria, mais a
 * data e hora oficial; e, acima deles, o cabeçalho com os campos opcionais escolhidos nos dados
 * da Câmara.
 *
 * <p>APROVADO (2026-12-18): o cabeçalho só aparece no modelo Institucional, que cresce 3 mm por linha. O
 * Minimalista (duas linhas) e o Compacto em linha (uma linha) ficam como aprovados, só com os
 * campos essenciais: não há espaço legível para mais texto em 75 mm.
 */
public record ConteudoDoSelo(List<String> cabecalho, String protocoloGeral, String identificacao, String dataHora,
        LogoDoSelo logo) {
    /** Altura acrescentada ao modelo Institucional por linha de cabeçalho. */
    public static final double MM_POR_LINHA_DE_CABECALHO = 3;

    public ConteudoDoSelo {
        cabecalho = List.copyOf(Objects.requireNonNullElse(cabecalho, List.of()));
        Objects.requireNonNull(protocoloGeral);
        Objects.requireNonNull(identificacao);
        Objects.requireNonNull(dataHora);
    }

    public ConteudoDoSelo(String protocoloGeral, String identificacao, String dataHora) {
        this(List.of(), protocoloGeral, identificacao, dataHora, null);
    }

    public ConteudoDoSelo(List<String> cabecalho, String protocoloGeral, String identificacao, String dataHora) {
        this(cabecalho, protocoloGeral, identificacao, dataHora, null);
    }

    /** A logo, se houver e se o modelo a mostrar (RN020–022: não no Compacto em linha). */
    public java.util.Optional<LogoDoSelo> logo(ModeloDeSelo modelo) {
        return logo != null && LogoDoSelo.cabeNo(modelo) ? java.util.Optional.of(logo) : java.util.Optional.empty();
    }

    /** Linhas de cabeçalho que o modelo mostra. */
    public List<String> cabecalho(ModeloDeSelo modelo) {
        return modelo == ModeloDeSelo.INSTITUCIONAL ? cabecalho : List.of();
    }

    /** Linhas essenciais, na ordem em que aparecem, conforme o modelo. */
    public List<String> essenciais(ModeloDeSelo modelo) {
        return switch (modelo) {
            case INSTITUCIONAL -> List.of("PROTOCOLO GERAL Nº " + protocoloGeral, identificacao, dataHora);
            case MINIMALISTA -> List.of("Protocolo " + protocoloGeral + "  ·  " + identificacao, dataHora);
            case COMPACTO_EM_LINHA -> List.of("Protocolo " + protocoloGeral + " · " + identificacao + " · " + dataHora);
        };
    }

    /** Todas as linhas, cabeçalho primeiro. */
    public List<String> linhas(ModeloDeSelo modelo) {
        List<String> l = new ArrayList<>(cabecalho(modelo));
        l.addAll(essenciais(modelo));
        return List.copyOf(l);
    }

    public double larguraMm(ModeloDeSelo modelo) {
        return modelo.larguraMm();
    }

    public double alturaMm(ModeloDeSelo modelo) {
        return modelo.alturaMm() + cabecalho(modelo).size() * MM_POR_LINHA_DE_CABECALHO;
    }
}
