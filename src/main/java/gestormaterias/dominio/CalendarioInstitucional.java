package gestormaterias.dominio;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Fuso horário institucional da Câmara (§2).
 *
 * <p>O exercício de um protocolo é o ano civil da data real no fuso institucional, nunca um ano
 * informado por quem chama: assim não é possível criar protocolos retroativos nem antecipados.
 *
 * <p>Padrão {@code America/Fortaleza} (horário de Brasília, sem horário de verão). APROVADO pelo
 * usuário em 2026-12-20: configurável pelo suporte entre os fusos do Brasil ({@link #FUSOS_DO_BRASIL}),
 * guardado no banco e aplicado na abertura do aplicativo.
 */
public record CalendarioInstitucional(ZoneId fuso) {
    public static final ZoneId FUSO_PADRAO = ZoneId.of("America/Fortaleza");

    /** Fusos do Brasil no banco de fusos IANA, com a região de cada um. */
    public static final java.util.Map<String, String> FUSOS_DO_BRASIL = fusos(
            "America/Noronha", "Fernando de Noronha (UTC−2)",
            "America/Fortaleza", "MA, PI, CE, RN, PB (horário de Brasília)",
            "America/Recife", "PE (horário de Brasília)",
            "America/Maceio", "AL, SE (horário de Brasília)",
            "America/Bahia", "BA (horário de Brasília)",
            "America/Belem", "PA leste, AP (horário de Brasília)",
            "America/Santarem", "PA oeste (horário de Brasília)",
            "America/Araguaina", "TO (horário de Brasília)",
            "America/Sao_Paulo", "DF, GO, MG, ES, RJ, SP, PR, SC, RS (horário de Brasília)",
            "America/Campo_Grande", "MS (UTC−4)",
            "America/Cuiaba", "MT (UTC−4)",
            "America/Porto_Velho", "RO (UTC−4)",
            "America/Boa_Vista", "RR (UTC−4)",
            "America/Manaus", "AM leste (UTC−4)",
            "America/Eirunepe", "AM oeste (UTC−5)",
            "America/Rio_Branco", "AC (UTC−5)");

    private static java.util.Map<String, String> fusos(String... pares) {
        java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put(ZoneId.of(pares[i]).getId(), pares[i + 1]); // ZoneId.of: o fuso existe nesta versão do Java
        }
        return java.util.Collections.unmodifiableMap(m);
    }

    public CalendarioInstitucional {
        Objects.requireNonNull(fuso, "fuso");
    }

    public static CalendarioInstitucional padrao() {
        return new CalendarioInstitucional(FUSO_PADRAO);
    }

    /** Exercício (ano civil) do instante, no fuso institucional. */
    public int exercicioDe(Instant instante) {
        return instante.atZone(fuso).getYear();
    }

    /** Data e hora locais do instante, no fuso institucional. */
    public LocalDateTime local(Instant instante) {
        return LocalDateTime.ofInstant(instante, fuso);
    }

    /**
     * Data e hora no fuso institucional, com o deslocamento explícito e precisão de segundos, para
     * registros legíveis e sem ambiguidade (ex.: {@code 2026-12-15T10:00:05-03:00}).
     */
    public String textoParaRegistro(Instant instante) {
        return instante.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).atZone(fuso).toOffsetDateTime().toString();
    }
}
