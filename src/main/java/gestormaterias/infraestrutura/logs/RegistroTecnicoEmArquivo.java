package gestormaterias.infraestrutura.logs;

import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.RegistroTecnico;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Logs técnicos em arquivos de texto UTF-8 na pasta {@code logs} dos dados (§13 RNF029).
 *
 * <p>Um arquivo por dia (data em UTC): {@code tecnico-2026-12-21.log}; passando do limite de
 * tamanho, continua em {@code tecnico-2026-12-21.2.log}. Uma linha por evento:
 * <pre>2026-12-21T20:34:58.123Z AVISO [main] copia_externa.falhou materia=… erro="…"</pre>
 * Erros trazem a pilha nas linhas seguintes, recuadas. Na abertura, e a cada troca de dia,
 * apaga os arquivos mais antigos que a retenção e, se ainda passarem do total, os mais antigos.
 *
 * <p>Registrar nunca lança exceção: se o disco falhar, o evento se perde e a operação segue.
 * REFERÊNCIA: 90 dias, 10 MB por arquivo, 50 MB no total.
 */
public final class RegistroTecnicoEmArquivo implements RegistroTecnico {
    public static final String PASTA = "logs";
    public static final int DIAS_DE_RETENCAO = 90;
    public static final long TAMANHO_DO_ARQUIVO = 10L * 1024 * 1024;
    public static final long TAMANHO_TOTAL = 50L * 1024 * 1024;
    static final int QUADROS_DA_PILHA = 25;
    static final int CAUSAS = 5;

    private static final Pattern NOME = Pattern.compile("tecnico-(\\d{4}-\\d{2}-\\d{2})(?:\\.(\\d+))?\\.log");
    private static final Pattern CHAVE = Pattern.compile("[a-z0-9_.]+");

    private final Path pasta;
    private final Relogio relogio;
    private final long tamanhoDoArquivo;
    private final long tamanhoTotal;
    private LocalDate diaAtual;
    private int parteAtual = 1;
    private int falhas;

    public RegistroTecnicoEmArquivo(Path pastaDeDados, Relogio relogio) {
        this(pastaDeDados, relogio, TAMANHO_DO_ARQUIVO, TAMANHO_TOTAL);
    }

    RegistroTecnicoEmArquivo(Path pastaDeDados, Relogio relogio, long tamanhoDoArquivo, long tamanhoTotal) {
        this.pasta = pastaDeDados.resolve(PASTA);
        this.relogio = Objects.requireNonNull(relogio, "relogio");
        this.tamanhoDoArquivo = tamanhoDoArquivo;
        this.tamanhoTotal = tamanhoTotal;
    }

    public Path pasta() { return pasta; }

    /** Quantos eventos se perderam por falha ao gravar, desde a abertura. */
    public synchronized int falhas() { return falhas; }

    @Override
    public void registrar(Nivel nivel, String evento, Map<String, ?> dados, Throwable erro) {
        try {
            Instant agora = relogio.agora();
            String texto = linha(agora, nivel, evento, dados) + System.lineSeparator() + pilha(erro);
            gravar(agora, texto);
        } catch (RuntimeException | IOException | StackOverflowError e) {
            synchronized (this) {
                falhas++;
            }
        }
    }

    private synchronized void gravar(Instant agora, String texto) throws IOException {
        LocalDate dia = LocalDate.ofInstant(agora, ZoneOffset.UTC);
        Files.createDirectories(pasta);
        if (!dia.equals(diaAtual)) {
            diaAtual = dia;
            parteAtual = ultimaParte(dia);
            limpar(dia);
        }
        byte[] bytes = texto.getBytes(StandardCharsets.UTF_8);
        Path arquivo = arquivo(dia, parteAtual);
        if (Files.exists(arquivo) && Files.size(arquivo) > 0 && Files.size(arquivo) + bytes.length > tamanhoDoArquivo) {
            parteAtual++;
            arquivo = arquivo(dia, parteAtual);
        }
        Files.write(arquivo, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private Path arquivo(LocalDate dia, int parte) {
        return pasta.resolve("tecnico-" + dia + (parte == 1 ? "" : "." + parte) + ".log");
    }

    private int ultimaParte(LocalDate dia) throws IOException {
        int maior = 1;
        for (Arquivo a : arquivos()) {
            if (a.dia().equals(dia)) {
                maior = Math.max(maior, a.parte());
            }
        }
        return maior;
    }

    private record Arquivo(Path caminho, LocalDate dia, int parte, long tamanho) {}

    private List<Arquivo> arquivos() throws IOException {
        List<Arquivo> lista = new ArrayList<>();
        if (!Files.isDirectory(pasta)) {
            return lista;
        }
        try (Stream<Path> s = Files.list(pasta)) {
            for (Path p : s.toList()) {
                Matcher m = NOME.matcher(p.getFileName().toString());
                if (m.matches() && Files.isRegularFile(p)) {
                    try {
                        lista.add(new Arquivo(p, LocalDate.parse(m.group(1)),
                                m.group(2) == null ? 1 : Integer.parseInt(m.group(2)), Files.size(p)));
                    } catch (DateTimeParseException | NumberFormatException e) {
                        // nome parecido, mas não é um log nosso: fica como está
                    }
                }
            }
        }
        lista.sort(Comparator.comparing(Arquivo::dia).thenComparing(Arquivo::parte));
        return lista;
    }

    /** Retenção: só apaga arquivos com o nome dos logs, nunca outra coisa da pasta. */
    private void limpar(LocalDate hoje) throws IOException {
        LocalDate limite = hoje.minusDays(DIAS_DE_RETENCAO);
        List<Arquivo> restantes = new ArrayList<>();
        for (Arquivo a : arquivos()) {
            if (a.dia().isBefore(limite)) {
                Files.deleteIfExists(a.caminho());
            } else {
                restantes.add(a);
            }
        }
        long total = restantes.stream().mapToLong(Arquivo::tamanho).sum();
        for (Arquivo a : restantes) {
            if (total <= tamanhoTotal || a.dia().equals(hoje)) {
                break;
            }
            Files.deleteIfExists(a.caminho());
            total -= a.tamanho();
        }
    }

    static String linha(Instant quando, Nivel nivel, String evento, Map<String, ?> dados) {
        StringBuilder b = new StringBuilder();
        b.append(quando.truncatedTo(ChronoUnit.MILLIS)).append(' ')
                .append(String.format("%-5s", nivel.rotulo())).append(" [")
                .append(Higienizacao.limpar(Thread.currentThread().getName())).append("] ")
                .append(chave(evento));
        if (dados != null) {
            for (Map.Entry<String, ?> e : dados.entrySet()) {
                b.append(' ').append(chave(e.getKey())).append('=').append(valor(e.getValue()));
            }
        }
        return b.toString();
    }

    private static String chave(String k) {
        String s = k == null ? "" : k.strip();
        return CHAVE.matcher(s).matches() ? s : "evento_invalido";
    }

    private static String valor(Object v) {
        if (v == null) {
            return "-";
        }
        String s = Higienizacao.limpar(String.valueOf(v));
        if (s.isEmpty() || s.chars().anyMatch(c -> c == ' ' || c == '"' || c == '=')) {
            return '"' + s.replace("\"", "'") + '"';
        }
        return s;
    }

    /** Classe, mensagem (higienizada) e quadros da pilha de cada causa; texto vazio sem erro. */
    static String pilha(Throwable erro) {
        if (erro == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        String nl = System.lineSeparator();
        Throwable t = erro;
        for (int causa = 0; t != null && causa <= CAUSAS; causa++, t = t.getCause()) {
            b.append("    ").append(causa == 0 ? "" : "causa: ").append(t.getClass().getName());
            String msg = Higienizacao.limpar(t.getMessage());
            if (msg != null && !msg.isEmpty()) {
                b.append(": ").append(msg);
            }
            b.append(nl);
            StackTraceElement[] quadros = t.getStackTrace();
            for (int i = 0; i < Math.min(QUADROS_DA_PILHA, quadros.length); i++) {
                b.append("        at ").append(quadros[i]).append(nl);
            }
            if (quadros.length > QUADROS_DA_PILHA) {
                b.append("        ... mais ").append(quadros.length - QUADROS_DA_PILHA).append(nl);
            }
            if (causa == 0) {
                for (Throwable s : t.getSuppressed()) {
                    b.append("    suprimida: ").append(s.getClass().getName());
                    String ms = Higienizacao.limpar(s.getMessage());
                    b.append(ms == null || ms.isEmpty() ? "" : ": " + ms).append(nl);
                }
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return b.toString();
    }

    @Override
    public Optional<Resumo> resumo(Instant desde) {
        try {
            LocalDate primeiro = LocalDate.ofInstant(desde, ZoneOffset.UTC);
            int erros = 0;
            int avisos = 0;
            String ultimo = null;
            String marcaDesde = desde.truncatedTo(ChronoUnit.MILLIS).toString();
            synchronized (this) {
                for (Arquivo a : arquivos()) {
                    if (a.dia().isBefore(primeiro)) {
                        continue;
                    }
                    for (String l : Files.readAllLines(a.caminho(), StandardCharsets.UTF_8)) {
                        if (l.startsWith(" ") || l.length() < 30 || !depois(l, marcaDesde, desde)) {
                            continue;
                        }
                        String nivel = l.substring(l.indexOf(' ') + 1).strip();
                        if (nivel.startsWith(Nivel.ERRO.rotulo() + " ")) {
                            erros++;
                            ultimo = l;
                        } else if (nivel.startsWith(Nivel.AVISO.rotulo() + " ")) {
                            avisos++;
                        }
                    }
                }
            }
            return Optional.of(new Resumo(pasta, erros, avisos, Optional.ofNullable(ultimo)));
        } catch (IOException | RuntimeException e) {
            return Optional.of(new Resumo(pasta, 0, 0, Optional.of("não foi possível ler os logs")));
        }
    }

    private static boolean depois(String linha, String marca, Instant desde) {
        String quando = linha.substring(0, linha.indexOf(' '));
        try {
            return !Instant.parse(quando).isBefore(desde);
        } catch (DateTimeParseException e) {
            return quando.compareTo(marca) >= 0;
        }
    }
}
