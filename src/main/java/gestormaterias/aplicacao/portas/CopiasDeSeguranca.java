package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Arquivos de backup e retrato do banco (§10).
 *
 * <p>Cada backup é um arquivo compactado e cifrado na subpasta {@link #SUBPASTA} do destino, com
 * o manifesto, o banco e os PDFs. É gravado com nome provisório, forçado para o disco, renomeado e
 * conferido por inteiro (SHA-256 de cada parte) antes de ser dado como concluído.
 *
 * <p>A criptografia é obrigatória: sem senha do backup definida, nenhum backup é gravado. A
 * chave derivada da senha fica guardada neste computador, para os backups automáticos; outro
 * computador precisa da senha para abrir os backups ({@link #desbloquear}) uma vez. Os backups antigos,
 * sem criptografia, continuam legíveis.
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

    /**
     * Arquivo de backup encontrado na pasta, com o manifesto lido.
     *
     * @param chave identificador da chave com que foi cifrado; vazio nos backups antigos, sem criptografia
     */
    record BackupEncontrado(Path arquivo, long tamanhoDoArquivo, ManifestoDeBackup manifesto, Optional<String> chave) {
        public BackupEncontrado {
            Objects.requireNonNull(arquivo, "arquivo");
            Objects.requireNonNull(manifesto, "manifesto");
            Objects.requireNonNull(chave, "chave");
        }

        public boolean cifrado() {
            return chave.isPresent();
        }
    }

    /** Arquivo na pasta de backups que não pôde ser lido como backup. */
    record ArquivoIlegivel(Path arquivo, String problema) {
    }

    /** Backup cifrado com uma senha cuja chave este computador não tem: abre com {@link #desbloquear}. */
    record ArquivoTrancado(Path arquivo, String chave) {
    }

    /** Senha do backup em uso: identificador da chave e quando foi definida. */
    record SenhaDoBackup(String chave, Instant definidaEm) {
    }

    /**
     * Cópia do banco guardada na pasta de dados antes de uma atualização do aplicativo ou de uma
     * restauração de backup.
     */
    record CopiaPreventiva(Path caminho, boolean antesDaRestauracao, Instant feitaEm, long tamanho) {
        public CopiaPreventiva {
            Objects.requireNonNull(caminho, "caminho");
            Objects.requireNonNull(feitaEm, "feitaEm");
        }

        public String descricao() {
            return antesDaRestauracao ? "antes da restauração" : "antes da atualização";
        }
    }

    record Listagem(List<BackupEncontrado> backups, List<ArquivoIlegivel> ilegiveis, List<ArquivoTrancado> trancados) {
        public Listagem {
            backups = List.copyOf(backups);
            ilegiveis = List.copyOf(ilegiveis);
            trancados = List.copyOf(trancados);
        }

        public List<ManifestoDeBackup> manifestos() {
            return backups.stream().map(BackupEncontrado::manifesto).toList();
        }
    }

    /** @throws gestormaterias.dominio.ErroDeDominio se a pasta não existir ou não aceitar gravação */
    void exigirPastaUtilizavel(Path destino);

    /** Senha do backup definida neste computador, se houver. */
    Optional<SenhaDoBackup> senhaDoBackup();

    /**
     * Define (ou troca) a senha do backup: os próximos backups são cifrados com a chave derivada
     * dela. As chaves anteriores continuam guardadas, para abrir os backups já feitos.
     */
    void definirSenhaDoBackup(String senha, Instant quando);

    /**
     * Tenta a senha nos backups trancados do destino; as chaves que conferirem ficam guardadas
     * neste computador junto com as anteriores (a senha atual não muda).
     *
     * @return quantos arquivos passaram a ser legíveis (zero se a senha não abrir nenhum)
     */
    int desbloquear(Path destino, String senha);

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
     * Grava o backup, cifrado com a chave da senha atual, na subpasta do destino e confere o
     * arquivo gravado.
     *
     * @throws gestormaterias.dominio.ErroDeDominio se a senha do backup não estiver definida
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

    /**
     * Extrai, numa só leitura do arquivo, os PDFs pedidos: cada um vai para um arquivo novo
     * obtido de {@code temporario} e é entregue a {@code recebido} (a conferência do conteúdo
     * fica com quem recebe).
     *
     * @throws BackupInvalido se algum dos PDFs pedidos não estiver no backup
     */
    void extrairDocumentos(BackupEncontrado backup, Set<String> hashes, Supplier<Path> temporario,
            BiConsumer<String, Path> recebido);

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

    /** Cópias preventivas do banco na pasta de dados, da mais antiga à mais recente. */
    List<CopiaPreventiva> copiasPreventivas();

    /** Apaga a cópia preventiva (arquivo ou pasta). */
    void apagarCopiaPreventiva(CopiaPreventiva copia);
}
