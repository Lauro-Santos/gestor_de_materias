package gestormaterias.infraestrutura.backup;

import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import gestormaterias.dominio.backup.ManifestoDeBackup.DocumentoNoBackup;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.infraestrutura.sqlite.ErroDePersistencia;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Backups em arquivos ZIP (compressão padrão do Java, sem biblioteca adicional), legíveis por
 * qualquer descompactador: {@code manifesto.txt}, {@code banco.db} e
 * {@code documentos/ab/<sha256>.pdf}.
 *
 * <p>O retrato do banco é feito com {@code VACUUM INTO} numa transação de leitura: consistente
 * mesmo com gravações em curso, sem copiar o arquivo do banco em uso nem o diário WAL. Os PDFs
 * incluídos são exatamente os registrados nesse retrato; como a guarda interna nunca altera nem
 * apaga um PDF, todos eles existem quando o retrato é feito.
 */
public final class BackupEmZip implements CopiasDeSeguranca {
    static final String MANIFESTO = "manifesto.txt";
    static final String BANCO = "banco.db";
    private static final String EXTENSAO = ".zip";
    private static final String PARCIAL = ".zip.parcial";
    private static final int BUFFER = 64 * 1024;
    private static final long LIMITE_DO_MANIFESTO = 64L * 1024 * 1024;

    private final BancoSqlite banco;
    private final Path pastaDeDados;
    private final Path trabalho;
    private final Path preparo;

    public BackupEmZip(BancoSqlite banco, Path pastaDeDados) {
        this.banco = Objects.requireNonNull(banco, "banco");
        this.pastaDeDados = pastaDeDados.toAbsolutePath().normalize();
        this.trabalho = this.pastaDeDados.resolve("backup-tmp");
        this.preparo = this.pastaDeDados.resolve(RestauracaoAgendada.PASTA_DE_PREPARO);
        limparTrabalho();
    }

    // ------------------------------------------------------------------ destino

    @Override
    public void exigirPastaUtilizavel(Path destino) {
        if (destino == null || !destino.isAbsolute()) {
            throw new ErroDeDominio("informe o caminho completo da pasta");
        }
        Path d = destino.normalize();
        if (d.startsWith(pastaDeDados) || pastaDeDados.startsWith(d)) {
            throw new ErroDeDominio("escolha uma pasta fora da pasta de dados do aplicativo");
        }
        if (!Files.isDirectory(d)) {
            throw new ErroDeDominio("a pasta não existe ou não está acessível: " + d);
        }
        Path teste = null;
        try {
            teste = Files.createTempFile(d, ".gestor-teste-", ".tmp");
        } catch (IOException e) {
            throw new ErroDeDominio("não é possível gravar na pasta " + d + " (" + e.getClass().getSimpleName() + ")");
        } finally {
            apagar(teste);
        }
    }

    @Override
    public boolean mesmaUnidadeDosDados(Path destino) {
        try {
            return Files.getFileStore(destino).equals(Files.getFileStore(pastaDeDados));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public Listagem listar(Path destino) {
        Path sub = destino.resolve(SUBPASTA);
        if (!Files.isDirectory(destino)) {
            throw new ErroDeDominio("a pasta de backup não está acessível: " + destino);
        }
        List<BackupEncontrado> backups = new ArrayList<>();
        List<ArquivoIlegivel> ilegiveis = new ArrayList<>();
        if (!Files.isDirectory(sub)) {
            return new Listagem(backups, ilegiveis);
        }
        List<Path> arquivos = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(sub, "*" + EXTENSAO)) {
            ds.forEach(arquivos::add);
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível ler a pasta de backup " + sub + " (" + e.getMessage() + ")");
        }
        arquivos.sort(Comparator.naturalOrder());
        Set<String> ids = new HashSet<>();
        for (Path p : arquivos) {
            try {
                ManifestoDeBackup m = lerManifesto(p);
                if (!ids.add(m.id())) {
                    ilegiveis.add(new ArquivoIlegivel(p, "cópia repetida de outro backup da pasta"));
                    continue;
                }
                backups.add(new BackupEncontrado(p, Files.size(p), m));
            } catch (BackupInvalido e) {
                ilegiveis.add(new ArquivoIlegivel(p, e.getMessage()));
            } catch (IOException e) {
                ilegiveis.add(new ArquivoIlegivel(p, "arquivo ilegível (" + e.getMessage() + ")"));
            }
        }
        backups.sort(Comparator.comparing(b -> b.manifesto().criadoEm()));
        return new Listagem(backups, ilegiveis);
    }

    private static ManifestoDeBackup lerManifesto(Path arquivo) throws IOException {
        try (ZipFile zf = new ZipFile(arquivo.toFile())) {
            ZipEntry e = zf.getEntry(MANIFESTO);
            if (e == null) {
                throw new BackupInvalido("o arquivo não tem manifesto de backup");
            }
            if (e.getSize() > LIMITE_DO_MANIFESTO) {
                throw new BackupInvalido("manifesto grande demais");
            }
            try (InputStream in = zf.getInputStream(e)) {
                return ManifestoDeBackup.ler(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (ZipException e) {
            throw new BackupInvalido("o arquivo não é um ZIP válido (" + e.getMessage() + ")");
        }
    }

    // ------------------------------------------------------------------ criação

    @Override
    public int versaoAtualDoBanco() {
        return banco.versaoDoEsquema();
    }

    @Override
    public RetratoDoBanco retratar() {
        Path arquivo = trabalho.resolve("retrato-" + UUID.randomUUID() + ".db");
        try {
            Files.createDirectories(trabalho);
            banco.retratarPara(arquivo);
            BancoSqlite.Inspecao i = BancoSqlite.inspecionar(arquivo);
            Digest d = digest(arquivo);
            return new RetratoDoBanco(arquivo, d.sha256(), d.tamanho(), i.versao(), i.documentos());
        } catch (IOException e) {
            apagar(arquivo);
            throw new UncheckedIOException("não foi possível preparar a cópia do banco", e);
        } catch (RuntimeException e) {
            apagar(arquivo);
            throw e;
        }
    }

    @Override
    public BackupEncontrado gravar(Path destino, String nome, ManifestoDeBackup manifesto, RetratoDoBanco retrato,
            Function<String, Path> documento) {
        if (!retrato.sha256().equals(manifesto.bancoSha256()) || retrato.tamanho() != manifesto.bancoTamanho()) {
            throw new IllegalArgumentException("o manifesto não corresponde ao retrato do banco");
        }
        Path sub = destino.resolve(SUBPASTA);
        Path parcial = null;
        Path definitivo = null;
        try {
            Files.createDirectories(sub);
            limparParciaisAntigos(sub);
            definitivo = livre(sub, nome);
            parcial = sub.resolve(definitivo.getFileName().toString().replace(EXTENSAO, PARCIAL));
            escrever(parcial, manifesto, retrato, documento);
            mover(parcial, definitivo);
            parcial = null;
            BackupEncontrado b = new BackupEncontrado(definitivo, Files.size(definitivo), manifesto);
            verificar(b);
            return b;
        } catch (IOException e) {
            apagar(parcial);
            apagar(definitivo);
            throw new ErroDeDominio("não foi possível gravar o backup em " + sub + " ("
                    + e.getClass().getSimpleName() + ": " + e.getMessage() + ")");
        } catch (RuntimeException e) {
            apagar(parcial);
            apagar(definitivo);
            throw e;
        }
    }

    private static void escrever(Path parcial, ManifestoDeBackup m, RetratoDoBanco retrato,
            Function<String, Path> documento) throws IOException {
        try (FileChannel canal = FileChannel.open(parcial, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(Channels.newOutputStream(canal), BUFFER))) {
            zip.setComment("Backup do Gestor de Matérias " + m.id());
            zip.putNextEntry(entrada(MANIFESTO, m.criadoEm()));
            zip.write(m.texto().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            copiar(retrato.arquivo(), zip, entrada(BANCO, m.criadoEm()), m.bancoSha256(), m.bancoTamanho(),
                    "o retrato do banco mudou durante o backup");
            for (DocumentoNoBackup d : m.contidosAqui()) {
                Path origem = documento.apply(d.hash());
                copiar(origem, zip, entrada(caminhoDoDocumento(d.hash()), m.criadoEm()), d.hash(), d.tamanho(),
                        "o PDF guardado " + origem + " foi alterado fora do sistema");
            }
            zip.finish();
            zip.flush();
            canal.force(true);
        } catch (NoSuchFileException e) {
            throw new BackupInvalido("um PDF registrado no banco não foi encontrado na guarda interna: " + e.getFile());
        }
    }

    private static ZipEntry entrada(String nome, Instant quando) {
        ZipEntry e = new ZipEntry(nome);
        e.setLastModifiedTime(FileTime.from(quando));
        return e;
    }

    static String caminhoDoDocumento(String hash) {
        return "documentos/" + hash.substring(0, 2) + "/" + hash + ".pdf";
    }

    /** Copia o arquivo para a entrada, conferindo o SHA-256 e o tamanho enquanto copia. */
    private static void copiar(Path origem, ZipOutputStream zip, ZipEntry entrada, String sha256, long tamanho,
            String seDivergir) throws IOException {
        zip.putNextEntry(entrada);
        MessageDigest sha = sha256();
        long total = 0;
        try (InputStream in = Files.newInputStream(origem)) {
            byte[] buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
                zip.write(buf, 0, n);
                total += n;
            }
        }
        zip.closeEntry();
        if (total != tamanho || !HexFormat.of().formatHex(sha.digest()).equals(sha256)) {
            throw new BackupInvalido(seDivergir);
        }
    }

    private static Path livre(Path pasta, String nome) {
        for (int i = 1;; i++) {
            String n = i == 1 ? nome : nome + " (" + i + ")";
            if (!Files.exists(pasta.resolve(n + EXTENSAO)) && !Files.exists(pasta.resolve(n + PARCIAL))) {
                return pasta.resolve(n + EXTENSAO);
            }
        }
    }

    /** Sobras de gravações interrompidas há mais de um dia. As recentes podem estar em andamento. */
    private static void limparParciaisAntigos(Path sub) throws IOException {
        Instant limite = Instant.now().minus(Duration.ofDays(1));
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(sub, "*" + PARCIAL)) {
            for (Path p : ds) {
                if (Files.getLastModifiedTime(p).toInstant().isBefore(limite)) {
                    apagar(p);
                }
            }
        }
    }

    // ------------------------------------------------------------------ conferência

    @Override
    public void verificar(BackupEncontrado b) {
        ManifestoDeBackup m = b.manifesto();
        try (ZipFile zf = new ZipFile(b.arquivo().toFile())) {
            Set<String> esperadas = new HashSet<>();
            esperadas.add(MANIFESTO);
            esperadas.add(BANCO);
            m.contidosAqui().forEach(d -> esperadas.add(caminhoDoDocumento(d.hash())));
            Set<String> encontradas = new HashSet<>();
            zf.stream().forEach(e -> encontradas.add(e.getName()));
            if (!encontradas.equals(esperadas)) {
                Set<String> faltam = new HashSet<>(esperadas);
                faltam.removeAll(encontradas);
                throw new BackupInvalido(faltam.isEmpty() ? "o backup tem arquivos que não constam do manifesto"
                        : "faltam " + faltam.size() + " arquivo(s) no backup");
            }
            try (InputStream in = zf.getInputStream(zf.getEntry(MANIFESTO))) {
                if (!ManifestoDeBackup.ler(new String(in.readAllBytes(), StandardCharsets.UTF_8)).equals(m)) {
                    throw new BackupInvalido("o manifesto do arquivo mudou");
                }
            }
            conferir(zf, BANCO, m.bancoSha256(), m.bancoTamanho());
            for (DocumentoNoBackup d : m.contidosAqui()) {
                conferir(zf, caminhoDoDocumento(d.hash()), d.hash(), d.tamanho());
            }
        } catch (ZipException e) {
            throw new BackupInvalido("arquivo de backup danificado: " + b.arquivo().getFileName() + " (" + e.getMessage() + ")");
        } catch (IOException e) {
            throw new BackupInvalido("não foi possível ler o backup " + b.arquivo().getFileName() + " (" + e.getMessage() + ")");
        }
    }

    private static void conferir(ZipFile zf, String nome, String sha256, long tamanho) throws IOException {
        MessageDigest sha = sha256();
        long total = 0;
        try (InputStream in = zf.getInputStream(zf.getEntry(nome))) {
            byte[] buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
                total += n;
            }
        }
        if (total != tamanho || !HexFormat.of().formatHex(sha.digest()).equals(sha256)) {
            throw new BackupInvalido("o conteúdo de " + nome + " não confere com o manifesto");
        }
    }

    @Override
    public void apagar(BackupEncontrado b) {
        try {
            Files.deleteIfExists(b.arquivo());
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível apagar o backup " + b.arquivo() + " (" + e.getMessage() + ")");
        }
    }

    @Override
    public void descartar(RetratoDoBanco retrato) {
        if (retrato != null) {
            apagar(retrato.arquivo());
        }
    }

    // ------------------------------------------------------------------ restauração

    @Override
    public RetratoDoBanco extrairBanco(BackupEncontrado b) {
        Path parcial = preparo.resolve("banco.db.parcial");
        try {
            Files.createDirectories(preparo);
            Files.deleteIfExists(parcial);
            extrair(b, BANCO, parcial);
            Digest d = digest(parcial);
            if (d.tamanho() != b.manifesto().bancoTamanho() || !d.sha256().equals(b.manifesto().bancoSha256())) {
                throw new BackupInvalido("o banco do backup não confere com o manifesto");
            }
            BancoSqlite.Inspecao i;
            try {
                i = BancoSqlite.inspecionar(parcial);
            } catch (ErroDePersistencia e) {
                throw new BackupInvalido("o banco do backup não pôde ser aberto: " + e.getMessage());
            }
            if (i.versao() > versaoAtualDoBanco()) {
                throw new BackupInvalido("o backup foi feito por uma versão mais nova do aplicativo; "
                        + "atualize o aplicativo antes de restaurar");
            }
            return new RetratoDoBanco(parcial, d.sha256(), d.tamanho(), i.versao(), i.documentos());
        } catch (IOException e) {
            apagar(parcial);
            throw new UncheckedIOException("não foi possível extrair o banco do backup", e);
        } catch (RuntimeException e) {
            apagar(parcial);
            throw e;
        }
    }

    @Override
    public void extrairDocumento(BackupEncontrado b, String hash, Path destino) {
        try {
            extrair(b, caminhoDoDocumento(hash), destino);
        } catch (IOException e) {
            throw new BackupInvalido("não foi possível extrair um PDF do backup " + b.arquivo().getFileName()
                    + " (" + e.getMessage() + ")");
        }
    }

    private static void extrair(BackupEncontrado b, String nome, Path destino) throws IOException {
        try (ZipFile zf = new ZipFile(b.arquivo().toFile())) {
            ZipEntry e = zf.getEntry(nome);
            if (e == null) {
                throw new BackupInvalido("o backup " + b.arquivo().getFileName() + " não contém " + nome);
            }
            try (InputStream in = zf.getInputStream(e);
                    FileChannel canal = FileChannel.open(destino, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                    OutputStream out = Channels.newOutputStream(canal)) {
                in.transferTo(out);
                out.flush();
                canal.force(true);
            }
        }
    }

    @Override
    public void agendarRestauracao(RetratoDoBanco retrato, Map<String, String> informacoes) {
        if (!preparo.equals(retrato.arquivo().getParent())) {
            throw new IllegalArgumentException("banco fora da área de preparo: " + retrato.arquivo());
        }
        RestauracaoAgendada.agendar(pastaDeDados, retrato.arquivo(), informacoes);
    }

    @Override
    public void cancelarRestauracaoAgendada() {
        RestauracaoAgendada.cancelar(pastaDeDados);
    }

    @Override
    public boolean restauracaoAgendada() {
        return RestauracaoAgendada.existe(pastaDeDados);
    }

    // ------------------------------------------------------------------ utilidades

    private void limparTrabalho() {
        if (!Files.isDirectory(trabalho)) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(trabalho)) {
            ds.forEach(BackupEmZip::apagar);
        } catch (IOException e) {
            // sobras de backups interrompidos; tenta de novo na próxima abertura
        }
    }

    static void mover(Path de, Path para) throws IOException {
        try {
            Files.move(de, para, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(de, para); // algumas pastas de rede não renomeiam de forma atômica
        }
        sincronizarPasta(para.getParent());
    }

    static void sincronizarPasta(Path pasta) {
        try (FileChannel canal = FileChannel.open(pasta, StandardOpenOption.READ)) {
            canal.force(true);
        } catch (IOException e) {
            // no Windows não é possível abrir a pasta; a renomeação já é durável no NTFS
        }
    }

    static void apagar(Path p) {
        if (p == null) {
            return;
        }
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            // fica para a próxima limpeza
        }
    }

    private record Digest(String sha256, long tamanho) {
    }

    private static Digest digest(Path arquivo) throws IOException {
        MessageDigest sha = sha256();
        long total = 0;
        try (InputStream in = Files.newInputStream(arquivo)) {
            byte[] buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
                total += n;
            }
        }
        return new Digest(HexFormat.of().formatHex(sha.digest()), total);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
