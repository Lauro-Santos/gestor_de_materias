package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Arquivos de backup e retrato do banco (§10).
 *
 * <p>Cada backup é um arquivo compactado na subpasta {@link #SUBPASTA} do destino, com o
 * manifesto, o banco e os PDFs. É gravado com nome provisório, forçado para o disco, renomeado e
 * conferido por inteiro (SHA-256 de cada parte) antes de ser dado como concluído.
 *
 * <p>A restauração é feita em duas fases: com o aplicativo aberto, o banco é extraído e
 * conferido numa área de preparo e a troca é agendada; na abertura seguinte, antes de abrir o
 * banco, o banco atual vai para uma cópia preventiva e o preparado entra no lugar.
 */
public interface CopiasDeSeguranca {
    String SUBPASTA = "gestor-materias-backups";

    /** Banco num arquivo avulso: retrato para backup ou banco extraído para restauração. */
    record RetratoDoBanco(Path arquivo, String sha256, long tamanho, int versao, Map<String, Long> documentos) {
        public RetratoDoBanco {
            Objects.requireNonNull(arquivo, "arquivo");
            documentos = Map.copyOf(documentos);
        }
    }

    /** Arquivo de backup encontrado na pasta, com o manifesto lido. */
    record BackupEncontrado(Path arquivo, long tamanhoDoArquivo, ManifestoDeBackup manifesto) {
        public BackupEncontrado {
            Objects.requireNonNull(arquivo, "arquivo");
            Objects.requireNonNull(manifesto, "manifesto");
        }
    }

    /** Arquivo na pasta de backups que não pôde ser lido como backup. */
    record ArquivoIlegivel(Path arquivo, String problema) {
    }

    record Listagem(List<BackupEncontrado> backups, List<ArquivoIlegivel> ilegiveis) {
        public Listagem {
            backups = List.copyOf(backups);
            ilegiveis = List.copyOf(ilegiveis);
        }

        public List<ManifestoDeBackup> manifestos() {
            return backups.stream().map(BackupEncontrado::manifesto).toList();
        }
    }

    /** @throws gestormaterias.dominio.ErroDeDominio se a pasta não existir ou não aceitar gravação */
    void exigirPastaUtilizavel(Path destino);

    /** Indica se o destino fica na mesma unidade de disco que a pasta de dados. */
    boolean mesmaUnidadeDosDados(Path destino);

    /** Backups da subpasta do destino, do mais antigo ao mais recente. */
    Listagem listar(Path destino);

    /** Versão do esquema do banco em uso. */
    int versaoAtualDoBanco();

    /**
     * Retrato consistente do banco em uso, conferido com {@code integrity_check}, num arquivo
     * temporário que deve ser descartado com {@link #descartar}.
     */
    RetratoDoBanco retratar();

    /**
     * Grava o backup na subpasta do destino e confere o arquivo gravado.
     *
     * @param nome nome do arquivo, sem extensão
     * @param documento caminho, na guarda interna, do PDF com aquele hash
     * @return o backup gravado
     */
    BackupEncontrado gravar(Path destino, String nome, ManifestoDeBackup manifesto, RetratoDoBanco banco,
            Function<String, Path> documento);

    /**
     * Lê o arquivo por inteiro e confere cada parte com o manifesto.
     *
     * @throws BackupInvalido se faltar parte, sobrar parte ou alguma não conferir
     */
    void verificar(BackupEncontrado backup);

    void apagar(BackupEncontrado backup);

    /** Apaga o arquivo do retrato ou do banco extraído. Nunca falha. */
    void descartar(RetratoDoBanco retrato);

    /**
     * Extrai o banco do backup para a área de preparo da restauração e o confere.
     *
     * @throws BackupInvalido se o banco não conferir ou for de uma versão mais nova do aplicativo
     */
    RetratoDoBanco extrairBanco(BackupEncontrado backup);

    /** Extrai um PDF do backup para o arquivo indicado (a conferência fica com quem chama). */
    void extrairDocumento(BackupEncontrado backup, String hash, Path destino);

    /**
     * Agenda a troca do banco pelo extraído, feita na próxima abertura do aplicativo.
     *
     * @param informacoes o que registrar na auditoria do banco restaurado
     */
    void agendarRestauracao(RetratoDoBanco banco, Map<String, String> informacoes);

    /** Desfaz o agendamento, se houver. */
    void cancelarRestauracaoAgendada();

    /** Indica se há uma restauração agendada para a próxima abertura. */
    boolean restauracaoAgendada();
}
