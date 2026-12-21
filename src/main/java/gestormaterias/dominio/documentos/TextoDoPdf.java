package gestormaterias.dominio.documentos;

import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Texto de um PDF guardado, para a pesquisa documental (§11). É lido no próprio computador. O
 * texto é o que o PDF traz como texto; página digitalizada (imagem) não tem texto até existir OCR.
 *
 * @param documento SHA-256 do PDF
 * @param texto texto normalizado das páginas, separadas por linha em branco; vazio se não houver
 * @param paginasComTexto páginas com pelo menos {@link #MINIMO_POR_PAGINA} letras ou algarismos
 * @param truncado o texto passou de {@link #MAXIMO_DE_CARACTERES} e foi cortado
 * @param detalhe motivo da falha, quando {@link Situacao#FALHOU}
 * @param versao versão do leitor que produziu este resultado
 * @param paginasPorOcr páginas cujo texto veio do OCR (entre as com texto)
 * @param confiancaDoOcr confiança média do OCR nessas páginas (0 a 100), nula se nenhuma
 * @param versaoDoOcr versão do OCR já tentado neste PDF; nula se ainda não tentado
 */
public record TextoDoPdf(String documento, Situacao situacao, String texto, int paginas, int paginasComTexto,
        boolean truncado, String detalhe, int versao, Instant lidoEm, int paginasPorOcr, Integer confiancaDoOcr,
        Integer versaoDoOcr) {

    /** Versão atual do OCR. Aumentar quando o OCR mudar (idioma, motor), para refazer o dos PDFs digitalizados. */
    public static final int VERSAO_DO_OCR = 1;

    /** Páginas sem texto reconhecidas por PDF, no máximo (REFERÊNCIA); as demais ficam sem texto. */
    public static final int MAXIMO_DE_PAGINAS_DO_OCR = 300;

    /** Versão atual do leitor. Aumentar quando a leitura mudar, para reler os PDFs já lidos. */
    public static final int VERSAO_DO_LEITOR = 1;

    /** Limite do texto guardado por PDF (REFERÊNCIA): cerca de mil páginas de texto corrido. */
    public static final int MAXIMO_DE_CARACTERES = 2_000_000;

    /**
     * Página com menos letras e algarismos que isto conta como sem texto (REFERÊNCIA): página
     * digitalizada às vezes traz só um número de página ou um carimbo como texto.
     */
    public static final int MINIMO_POR_PAGINA = 20;

    public enum Situacao {
        /** Todas as páginas têm texto. */
        COM_TEXTO("com texto"),
        /** Algumas páginas sem texto (provavelmente digitalizadas). */
        PARCIAL("com páginas sem texto"),
        /** Nenhuma página com texto: PDF digitalizado; precisa de OCR. */
        SEM_TEXTO("sem texto (digitalizado)"),
        /** O texto não pôde ser lido. */
        FALHOU("leitura falhou");

        private final String descricao;

        Situacao(String descricao) {
            this.descricao = descricao;
        }

        public String descricao() {
            return descricao;
        }
    }

    public TextoDoPdf {
        Objects.requireNonNull(documento);
        Objects.requireNonNull(situacao);
        texto = Objects.requireNonNullElse(texto, "");
        Objects.requireNonNull(lidoEm);
        if (paginas <= 0 || paginasComTexto < 0 || paginasComTexto > paginas || versao <= 0
                || paginasPorOcr < 0 || paginasPorOcr > paginasComTexto
                || (confiancaDoOcr != null && (confiancaDoOcr < 0 || confiancaDoOcr > 100))) {
            throw new IllegalArgumentException("leitura de texto inválida");
        }
    }

    private static final String[] LIGADURAS = {"\uFB00", "ff", "\uFB01", "fi", "\uFB02", "fl", "\uFB03", "ffi",
        "\uFB04", "ffl", "\uFB05", "st", "\uFB06", "st"};
    private static final Pattern HIFEN_NO_FIM_DA_LINHA = Pattern.compile("(\\p{L})-[ \\t]*\\R[ \\t]*(\\p{Ll})");
    private static final Pattern ESPACOS = Pattern.compile("[\\p{Zs}\\t]+");
    private static final Pattern LINHAS_VAZIAS = Pattern.compile("[ \\t]*(?:\\R[ \\t]*)+");
    private static final Pattern LETRA_OU_ALGARISMO = Pattern.compile("[\\p{L}\\p{N}]");

    /** Resultado da leitura: o texto de cada página, na ordem, como o PDF o traz. */
    public static TextoDoPdf lido(String documento, List<String> paginas, Instant agora) {
        return montar(documento, paginas, List.of(), agora, null, null);
    }

    /**
     * Páginas que o OCR deve tentar: as sem texto próprio, até {@link #MAXIMO_DE_PAGINAS_DO_OCR}.
     *
     * @return números das páginas, a partir de 1
     */
    public static List<Integer> paginasParaOcr(List<String> paginas) {
        List<Integer> r = new java.util.ArrayList<>();
        for (int i = 0; i < paginas.size() && r.size() < MAXIMO_DE_PAGINAS_DO_OCR; i++) {
            if (!temTexto(normalizar(paginas.get(i)))) {
                r.add(i + 1);
            }
        }
        return r;
    }

    /**
     * Resultado com OCR: páginas com texto próprio ficam como estão; as demais recebem o texto
     * reconhecido, quando houver. Registra que o OCR foi tentado (versão atual).
     *
     * @param detalheDoOcr motivo, se o OCR falhou (as páginas ficam como estavam)
     */
    public static TextoDoPdf comOcr(String documento, List<String> paginas, List<PaginaReconhecida> reconhecidas,
            Instant agora, String detalheDoOcr) {
        return montar(documento, paginas, reconhecidas, agora, VERSAO_DO_OCR,
                detalheDoOcr == null ? null : "OCR falhou: " + detalheDoOcr.strip());
    }

    private static TextoDoPdf montar(String documento, List<String> paginas, List<PaginaReconhecida> reconhecidas,
            Instant agora, Integer versaoDoOcr, String detalhe) {
        if (paginas.isEmpty()) {
            throw new IllegalArgumentException("PDF sem páginas");
        }
        java.util.Map<Integer, PaginaReconhecida> porPagina = new java.util.HashMap<>();
        for (PaginaReconhecida r : reconhecidas) {
            porPagina.put(r.pagina(), r);
        }
        StringBuilder sb = new StringBuilder();
        int comTexto = 0;
        int porOcr = 0;
        long somaDaConfianca = 0;
        boolean truncado = false;
        for (int i = 0; i < paginas.size(); i++) {
            String t = normalizar(paginas.get(i));
            PaginaReconhecida ocr = porPagina.get(i + 1);
            if (!temTexto(t) && ocr != null && temTexto(normalizar(ocr.texto()))) {
                t = normalizar(ocr.texto());
                porOcr++;
                somaDaConfianca += ocr.confianca();
            }
            if (temTexto(t)) {
                comTexto++;
            }
            if (t.isEmpty() || truncado) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            if (sb.length() + t.length() > MAXIMO_DE_CARACTERES) {
                sb.append(t, 0, Math.max(0, MAXIMO_DE_CARACTERES - sb.length()));
                truncado = true;
            } else {
                sb.append(t);
            }
        }
        Situacao s = comTexto == paginas.size() ? Situacao.COM_TEXTO
                : comTexto == 0 ? Situacao.SEM_TEXTO : Situacao.PARCIAL;
        return new TextoDoPdf(documento, s, sb.toString(), paginas.size(), comTexto, truncado, detalhe,
                VERSAO_DO_LEITOR, agora, porOcr, porOcr == 0 ? null : (int) Math.round((double) somaDaConfianca / porOcr),
                versaoDoOcr);
    }

    private static boolean temTexto(String normalizado) {
        return contarLetras(normalizado) >= MINIMO_POR_PAGINA;
    }

    /** A leitura falhou; o PDF continua guardado e protocolável, só não entra na pesquisa documental. */
    public static TextoDoPdf falhou(String documento, int paginas, String motivo, Instant agora) {
        return new TextoDoPdf(documento, Situacao.FALHOU, "", paginas, 0, false,
                motivo == null || motivo.isBlank() ? "motivo desconhecido" : motivo.strip(), VERSAO_DO_LEITOR, agora,
                0, null, null);
    }

    /**
     * Ligaduras tipográficas desfeitas ("ﬁ" vira "fi"), sem hífen opcional, palavra
     * partida no fim da linha emendada ("legis-/lação" vira "legislação"), espaços repetidos
     * reduzidos e linhas vazias removidas.
     */
    public static String normalizar(String pagina) {
        if (pagina == null) {
            return "";
        }
        // NFC, e não NFKC: NFKC trocaria "1º" e "Nº" por "1o" e "No", diferente do que se digita.
        String t = Normalizer.normalize(pagina, Normalizer.Form.NFC).replace("\u00AD", "").replace('\u0000', ' ');
        for (int i = 0; i < LIGADURAS.length; i += 2) {
            t = t.replace(LIGADURAS[i], LIGADURAS[i + 1]);
        }
        t = HIFEN_NO_FIM_DA_LINHA.matcher(t).replaceAll("$1$2");
        t = ESPACOS.matcher(t).replaceAll(" ");
        t = LINHAS_VAZIAS.matcher(t).replaceAll("\n");
        return t.strip();
    }

    private static int contarLetras(String t) {
        int n = 0;
        var m = LETRA_OU_ALGARISMO.matcher(t);
        while (m.find()) {
            n++;
        }
        return n;
    }

    /** Lido pela versão atual do leitor. */
    public boolean atual() {
        return versao >= VERSAO_DO_LEITOR;
    }

    /** PDF com páginas sem texto em que o OCR (na versão atual) ainda não foi tentado. */
    public boolean aguardaOcr() {
        return (situacao == Situacao.SEM_TEXTO || situacao == Situacao.PARCIAL)
                && (versaoDoOcr == null || versaoDoOcr < VERSAO_DO_OCR);
    }

    public String descricao() {
        String ocr = paginasPorOcr == 0 ? ""
                : " (" + paginasPorOcr + (paginasPorOcr == 1 ? " página" : " páginas") + " por OCR, confiança média "
                        + confiancaDoOcr + "%)";
        String corte = truncado ? " (cortado no limite)" : "";
        String falhaDoOcr = detalhe != null && situacao != Situacao.FALHOU ? "; " + detalhe : "";
        return switch (situacao) {
            case COM_TEXTO -> "com texto" + ocr + corte;
            case PARCIAL -> paginasComTexto + " de " + paginas + " páginas com texto" + ocr + corte
                    + (aguardaOcr() ? "; OCR das demais ainda não feito" : "") + falhaDoOcr;
            case SEM_TEXTO -> (aguardaOcr() ? "sem texto: PDF digitalizado, aguardando OCR"
                    : "sem texto: o OCR não reconheceu texto") + falhaDoOcr;
            case FALHOU -> "leitura do texto falhou: " + detalhe;
        };
    }
}
