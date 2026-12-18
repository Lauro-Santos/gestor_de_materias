package gestormaterias.infraestrutura.backup;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Troca do banco pelo restaurado, feita na abertura do aplicativo, com a trava de instância
 * obtida e antes de abrir o banco (§10: "trocar dados com aplicativo fechado para escrita").
 *
 * <p>Passos, todos repetíveis se o computador desligar no meio:
 * <ol>
 *   <li>o marcador recebe o nome da pasta da cópia preventiva;</li>
 *   <li>o banco atual (com os arquivos -wal e -shm) é movido para essa pasta;</li>
 *   <li>o banco preparado é movido para o lugar do atual;</li>
 *   <li>depois de registrada a restauração na auditoria do banco restaurado, o marcador é apagado.</li>
 * </ol>
 * Os passos 2 e 3 só acontecem enquanto existir o banco preparado; por isso, repetidos, nunca
 * movem o banco já restaurado. Os PDFs não são trocados: a guarda interna só acrescenta, e os
 * PDFs do backup são gravados nela já na preparação.
 */
public final class RestauracaoAgendada {
    public static final String PASTA_DE_PREPARO = "restauracao";
    public static final String PASTA_PREVENTIVA = "antes-da-restauracao";
    static final String MARCADOR = "agendada.properties";
    static final String PREPARADO = "banco.db";
    /** Chave, nas informações devolvidas, com a pasta da cópia preventiva do banco anterior. */
    public static final String COPIA_PREVENTIVA = "copia_preventiva";
    private static final String[] SUFIXOS = {"", "-wal", "-shm", "-journal"};

    private RestauracaoAgendada() {}

    static void agendar(Path pastaDeDados, Path bancoExtraido, Map<String, String> informacoes) {
        Path preparo = pastaDeDados.resolve(PASTA_DE_PREPARO);
        try {
            BackupEmZip.mover(bancoExtraido, preparo.resolve(PREPARADO));
            gravarMarcador(preparo, informacoes);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível agendar a restauração", e);
        }
    }

    static boolean existe(Path pastaDeDados) {
        return Files.exists(pastaDeDados.resolve(PASTA_DE_PREPARO).resolve(MARCADOR));
    }

    static void cancelar(Path pastaDeDados) {
        Path preparo = pastaDeDados.resolve(PASTA_DE_PREPARO);
        BackupEmZip.apagar(preparo.resolve(MARCADOR));
        BackupEmZip.apagar(preparo.resolve(PREPARADO));
    }

    /**
     * Aplica a restauração agendada, se houver.
     *
     * @param arquivoDoBanco nome do arquivo do banco dentro da pasta de dados
     * @return as informações do agendamento, com a pasta da cópia preventiva; vazio se nada estava agendado
     */
    public static Optional<Map<String, String>> aplicar(Path pastaDeDados, String arquivoDoBanco) {
        Path preparo = pastaDeDados.resolve(PASTA_DE_PREPARO);
        Path marcador = preparo.resolve(MARCADOR);
        if (!Files.exists(marcador)) {
            return Optional.empty();
        }
        try {
            Map<String, String> info = lerMarcador(marcador);
            Path preparado = preparo.resolve(PREPARADO);
            Path banco = pastaDeDados.resolve(arquivoDoBanco);
            if (Files.exists(preparado)) {
                if (!info.containsKey(COPIA_PREVENTIVA)) {
                    String quando = DateTimeFormatter.ofPattern("uuuu-MM-dd HHmmss").withZone(ZoneOffset.UTC)
                            .format(Instant.now());
                    info.put(COPIA_PREVENTIVA, pastaDeDados.resolve(PASTA_PREVENTIVA).resolve(quando + " UTC").toString());
                    gravarMarcador(preparo, info);
                }
                Path preventiva = Path.of(info.get(COPIA_PREVENTIVA));
                Files.createDirectories(preventiva);
                for (String sufixo : SUFIXOS) {
                    Path atual = pastaDeDados.resolve(arquivoDoBanco + sufixo);
                    if (Files.exists(atual)) {
                        BackupEmZip.mover(atual, preventiva.resolve(arquivoDoBanco + sufixo));
                    }
                }
                BackupEmZip.mover(preparado, banco);
            } else if (!Files.exists(banco)) {
                throw new IllegalStateException("restauração interrompida: o banco preparado não foi encontrado em "
                        + preparo + "; procure o suporte");
            }
            return Optional.of(info);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível concluir a restauração agendada; procure o suporte", e);
        }
    }

    /** Apaga o marcador, depois de registrada a restauração na auditoria. */
    public static void concluir(Path pastaDeDados) {
        Path preparo = pastaDeDados.resolve(PASTA_DE_PREPARO);
        BackupEmZip.apagar(preparo.resolve(MARCADOR));
        BackupEmZip.sincronizarPasta(preparo);
    }

    private static Map<String, String> lerMarcador(Path marcador) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(marcador)) {
            p.load(in);
        }
        Map<String, String> m = new LinkedHashMap<>();
        new TreeMap<>(p).forEach((k, v) -> m.put(k.toString(), v.toString()));
        return m;
    }

    private static void gravarMarcador(Path preparo, Map<String, String> informacoes) throws IOException {
        Properties p = new Properties();
        p.putAll(informacoes);
        Path tmp = preparo.resolve(MARCADOR + ".parcial");
        Files.deleteIfExists(tmp);
        try (FileChannel canal = FileChannel.open(tmp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                OutputStream out = Channels.newOutputStream(canal)) {
            p.store(out, "Restauracao agendada pelo Gestor de Materias");
            out.flush();
            canal.force(true);
        }
        BackupEmZip.mover(tmp, preparo.resolve(MARCADOR));
    }
}
