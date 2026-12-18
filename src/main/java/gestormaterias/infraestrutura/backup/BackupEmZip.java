package gestormaterias.infraestrutura.backup;

import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.backup.BackupInvalido;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import gestormaterias.dominio.backup.ManifestoDeBackup.DocumentoNoBackup;
import gestormaterias.infraestrutura.backup.CifraDeBackup.Cabecalho;
import gestormaterias.infraestrutura.backup.CifraDeBackup.Chave;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.infraestrutura.sqlite.ErroDePersistencia;
import java.io.BufferedInputStream;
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
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Backups em arquivos ZIP (compressão padrão do Java, sem biblioteca adicional) com
 * {@code manifesto.txt} (sempre a primeira entrada), {@code banco.db} e
 * {@code documentos/ab/<sha256>.pdf}, cifrados por inteiro ({@link CifraDeBackup}) em arquivos
 * {@value #EXTENSAO}. Os backups antigos, {@code .zip} sem criptografia, continuam legíveis. Toda
 * leitura é sequencial, do começo ao fim, como exige o arquivo cifrado.
 *
 * <p>O retrato do banco é feito com {@code VACUUM INTO} numa transação de leitura: consistente
 * mesmo com gravações em curso, sem copiar o arquivo do banco em uso nem o diário WAL. Os PDFs
 * incluídos são exatamente os registrados nesse retrato; como a guarda interna nunca altera nem
 * apaga um PDF, todos eles existem quando o retrato é feito.
 */
public final class BackupEmZip implements CopiasDeSeguranca {
    static final String MANIFESTO = "manifesto.txt";
    static final String BANCO = "banco.db";
    /** Backup cifrado. */
    static final String EXTENSAO = ".gmbk";
    /** Backup antigo, sem criptografia: só lido, nunca mais gravado. */
    static final String EXTENSAO_ANTIGA = ".zip";
    private static final String PARCIAL = ".parcial";
    private static final int BUFFER = 64 * 1024;
    private static final int LIMITE_DO_MANIFESTO = 64 * 1024 * 1024;

    private final BancoSqlite banco;
    private final Path pastaDeDados;
    private final Path trabalho;
    private final Path preparo;
    private final Argon2idSenhas.Parametros kdf;
    private final ChavesDeBackup chaves;
    private final SecureRandom aleatorio = new SecureRandom();

    public BackupEmZip(BancoSqlite banco, Path pastaDeDados) {
        this(banco, pastaDeDados, Argon2idSenhas.PADRAO);
    }

    /** @param kdf parâmetros do Argon2id para derivar a chave das novas senhas do backup */
    public BackupEmZip(BancoSqlite banco, Path pastaDeDados, Argon2idSenhas.Parametros kdf) {
        this.banco = Objects.requireNonNull(banco, "banco");
        this.pastaDeDados = pastaDeDados.toAbsolutePath().normalize();
        this.trabalho = this.pastaDeDados.resolve("backup-tmp");
        this.preparo = this.pastaDeDados.resolve(RestauracaoAgendada.PASTA_DE_PREPARO);
        this.kdf = Objects.requireNonNull(kdf, "kdf");
        this.chaves = new ChavesDeBackup(this.pastaDeDados);
        limparTrabalho();
    }

    // ------------------------------------------------------------------ senha

    @Override
    public Optional<SenhaDoBackup> senhaDoBackup() {
        return chaves.atual().map(r -> new SenhaDoBackup(r.chave().id(), r.definidaEm()));
    }

    @Override
    public void definirSenhaDoBackup(String senha, Instant quando) {
        Objects.requireNonNull(senha, "senha");
        chaves.definir(Chave.nova(senha, kdf, aleatorio), quando);
    }

    @Override
    public int desbloquear(Path destino, String senha) {
        Objects.requireNonNull(senha, "senha");
        Map<String, Optional<Chave>> tentadas = new HashMap<>();
        int abertos = 0;
        for (ArquivoTrancado t : listar(destino).trancados()) {
            Optional<Chave> c = tentadas.computeIfAbsent(t.chave(), id -> {
                try (InputStream in = Files.newInputStream(t.arquivo())) {
                    return CifraDeBackup.lerCabecalho(in).abrir(senha);
                } catch (IOException | BackupInvalido e) {
                    return Optional.empty();
                }
            });
            if (c.isPresent()) {
                chaves.guardar(c.get(), Instant.now());
                abertos++;
            }
        }
        return abertos;
    }

    private Optional<Chave> chave(String id) {
        return chaves.porId(id);
    }

    /** Backup cifrado com chave desconhecida neste computador. */
    private static final class Trancado extends Exception {
        private static final long serialVersionUID = 1L;
        final String chave;

        Trancado(String chave) {
            super(null, null, false, false);
            this.chave = chave;
        }
    }

    /** Conteúdo ZIP de um arquivo de backup, já decifrado, com o identificador da chave. */
    private record Conteudo(InputStream zip, Optional<String> chave) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    private Conteudo abrir(Path arquivo) throws IOException, Trancado {
        InputStream bruto = new BufferedInputStream(Files.newInputStream(arquivo), BUFFER);
        try {
            bruto.mark(CifraDeBackup.MAGICO.length);
            byte[] inicio = bruto.readNBytes(CifraDeBackup.MAGICO.length);
            bruto.reset();
            if (!CifraDeBackup.cifrado(inicio)) {
                return new Conteudo(bruto, Optional.empty());
            }
            Cabecalho c = CifraDeBackup.lerCabecalho(bruto);
            Chave k = chave(c.idDaChave()).orElseThrow(() -> new Trancado(c.idDaChave()));
            return new Conteudo(new BufferedInputStream(CifraDeBackup.decifrar(bruto, c, k), BUFFER),
                    Optional.of(k.id()));
        } catch (IOException | RuntimeException | Trancado e) {
            bruto.close();
            throw e;
        }
    }

    private Conteudo abrir(BackupEncontrado b) throws IOException {
        try {
            return abrir(b.arquivo());
        } catch (Trancado e) {
            throw new BackupInvalido("o backup " + b.arquivo().getFileName()
                    + " foi cifrado com outra senha; informe a senha do backup");
        }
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
        List<ArquivoTrancado> trancados = new ArrayList<>();
        if (!Files.isDirectory(sub)) {
            return new Listagem(backups, ilegiveis, trancados);
        }
        List<Path> arquivos = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(sub, "*{" + EXTENSAO + "," + EXTENSAO_ANTIGA + "}")) {
            ds.forEach(arquivos::add);
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível ler a pasta de backup " + sub + " (" + e.getMessage() + ")");
        }
        arquivos.sort(Comparator.naturalOrder());
        Set<String> ids = new HashSet<>();
        for (Path p : arquivos) {
            try (Conteudo c = abrir(p)) {
                ManifestoDeBackup m = lerManifesto(c.zip());
                if (!ids.add(m.id())) {
                    ilegiveis.add(new ArquivoIlegivel(p, "cópia repetida de outro backup da pasta"));
                    continue;
                }
                backups.add(new BackupEncontrado(p, Files.size(p), m, c.chave()));
            } catch (Trancado e) {
                trancados.add(new ArquivoTrancado(p, e.chave));
            } catch (BackupInvalido e) {
                ilegiveis.add(new ArquivoIlegivel(p, e.getMessage()));
            } catch (IOException e) {
                ilegiveis.add(new ArquivoIlegivel(p, "arquivo ilegível (" + e.getMessage() + ")"));
            }
        }
        backups.sort(Comparator.comparing(b -> b.manifesto().criadoEm()));
        return new Listagem(backups, ilegiveis, trancados);
    }

    /** Lê o manifesto, que é sempre a primeira entrada (não fecha o fluxo). */
    private static ManifestoDeBackup lerManifesto(InputStream conteudo) throws IOException {
        try {
            ZipInputStream zip = new ZipInputStream(conteudo);
            ZipEntry e = zip.getNextEntry();
            if (e == null || !e.getName().equals(MANIFESTO)) {
                throw new BackupInvalido("o arquivo não tem manifesto de backup");
            }
            return ManifestoDeBackup.ler(lerTexto(zip));
        } catch (ZipException e) {
            throw new BackupInvalido("o arquivo não é um backup válido (" + e.getMessage() + ")");
        }
    }

    private static String lerTexto(InputStream in) throws IOException {
        byte[] b = in.readNBytes(LIMITE_DO_MANIFESTO + 1);
        if (b.length > LIMITE_DO_MANIFESTO) {
            throw new BackupInvalido("manifesto grande demais");
        }
        return new String(b, StandardCharsets.UTF_8);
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
        Chave chave = chaves.atual().orElseThrow(() -> new ErroDeDominio(
                "a senha do backup não foi definida: nenhum backup é gravado sem criptografia")).chave();
        Path sub = destino.resolve(SUBPASTA);
        Path parcial = null;
        Path definitivo = null;
        try {
            Files.createDirectories(sub);
            limparParciaisAntigos(sub);
            definitivo = livre(sub, nome);
            parcial = sub.resolve(definitivo.getFileName() + PARCIAL);
            escrever(parcial, manifesto, retrato, documento, chave);
            mover(parcial, definitivo);
            parcial = null;
            BackupEncontrado b = new BackupEncontrado(definitivo, Files.size(definitivo), manifesto,
                    Optional.of(chave.id()));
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

    private void escrever(Path parcial, ManifestoDeBackup m, RetratoDoBanco retrato,
            Function<String, Path> documento, Chave chave) throws IOException {
        try (FileChannel canal = FileChannel.open(parcial, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            OutputStream arquivo = new BufferedOutputStream(Channels.newOutputStream(canal), BUFFER);
            try (ZipOutputStream zip = new ZipOutputStream(CifraDeBackup.cifrar(arquivo, chave, aleatorio))) {
                escreverZip(zip, m, retrato, documento);
            }
            canal.force(true);
        } catch (NoSuchFileException e) {
            throw new BackupInvalido("um PDF registrado no banco não foi encontrado na guarda interna: " + e.getFile());
        }
    }

    private static void escreverZip(ZipOutputStream zip, ManifestoDeBackup m, RetratoDoBanco retrato,
            Function<String, Path> documento) throws IOException {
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
            if (!Files.exists(pasta.resolve(n + EXTENSAO)) && !Files.exists(pasta.resolve(n + EXTENSAO + PARCIAL))
                    && !Files.exists(pasta.resolve(n + EXTENSAO_ANTIGA))) {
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
        Map<String, Parte> esperadas = new HashMap<>();
        esperadas.put(BANCO, new Parte(m.bancoSha256(), m.bancoTamanho()));
        m.contidosAqui().forEach(d -> esperadas.put(caminhoDoDocumento(d.hash()), new Parte(d.hash(), d.tamanho())));
        try (Conteudo c = abrir(b)) {
            if (!c.chave().equals(b.chave())) {
                throw new BackupInvalido("o arquivo de backup foi trocado depois de listado");
            }
            ZipInputStream zip = new ZipInputStream(c.zip());
            ZipEntry e = zip.getNextEntry();
            if (e == null || !e.getName().equals(MANIFESTO)) {
                throw new BackupInvalido("o arquivo não tem manifesto de backup");
            }
            if (!ManifestoDeBackup.ler(lerTexto(zip)).equals(m)) {
                throw new BackupInvalido("o manifesto do arquivo mudou");
            }
            Set<String> vistas = new HashSet<>();
            while ((e = zip.getNextEntry()) != null) {
                Parte p = esperadas.get(e.getName());
                if (p == null || !vistas.add(e.getName())) {
                    throw new BackupInvalido("o backup tem arquivos que não constam do manifesto");
                }
                Digest d = digest(zip);
                if (d.tamanho() != p.tamanho() || !d.sha256().equals(p.sha256())) {
                    throw new BackupInvalido("o conteúdo de " + e.getName() + " não confere com o manifesto");
                }
            }
            if (vistas.size() != esperadas.size()) {
                throw new BackupInvalido("faltam " + (esperadas.size() - vistas.size()) + " arquivo(s) no backup");
            }
            CifraDeBackup.esgotar(c.zip()); // confere o último segmento cifrado
        } catch (ZipException e) {
            throw new BackupInvalido("arquivo de backup danificado: " + b.arquivo().getFileName() + " (" + e.getMessage() + ")");
        } catch (IOException e) {
            throw new BackupInvalido("não foi possível ler o backup " + b.arquivo().getFileName() + " (" + e.getMessage() + ")");
        }
    }

    private record Parte(String sha256, long tamanho) {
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
    public void extrairDocumentos(BackupEncontrado b, Set<String> hashes, Supplier<Path> temporario,
            BiConsumer<String, Path> recebido) {
        Set<String> faltam = new HashSet<>(hashes);
        Map<String, String> porNome = new HashMap<>();
        hashes.forEach(h -> porNome.put(caminhoDoDocumento(h), h));
        try (Conteudo c = abrir(b)) {
            ZipInputStream zip = new ZipInputStream(c.zip());
            ZipEntry e;
            while (!faltam.isEmpty() && (e = zip.getNextEntry()) != null) {
                String hash = porNome.get(e.getName());
                if (hash == null || !faltam.remove(hash)) {
                    continue;
                }
                Path destino = temporario.get();
                gravarArquivo(zip, destino);
                recebido.accept(hash, destino);
            }
        } catch (IOException e) {
            throw new BackupInvalido("não foi possível extrair os PDFs do backup " + b.arquivo().getFileName()
                    + " (" + e.getMessage() + ")");
        }
        if (!faltam.isEmpty()) {
            throw new BackupInvalido("o backup " + b.arquivo().getFileName() + " não contém " + faltam.size()
                    + " PDF(s) do manifesto");
        }
    }

    private void extrair(BackupEncontrado b, String nome, Path destino) throws IOException {
        try (Conteudo c = abrir(b)) {
            ZipInputStream zip = new ZipInputStream(c.zip());
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (e.getName().equals(nome)) {
                    gravarArquivo(zip, destino);
                    return;
                }
            }
        }
        throw new BackupInvalido("o backup " + b.arquivo().getFileName() + " não contém " + nome);
    }

    private static void gravarArquivo(InputStream in, Path destino) throws IOException {
        try (FileChannel canal = FileChannel.open(destino, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                OutputStream out = Channels.newOutputStream(canal)) {
            in.transferTo(out);
            out.flush();
            canal.force(true);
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

    // ------------------------------------------------------------------ cópias preventivas

    private static final java.util.regex.Pattern DATA_NO_NOME =
            java.util.regex.Pattern.compile("(\\d{4}-\\d{2}-\\d{2} \\d{6}) UTC");
    private static final java.time.format.DateTimeFormatter FORMATO_DO_NOME =
            java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HHmmss").withZone(java.time.ZoneOffset.UTC);

    @Override
    public List<CopiaPreventiva> copiasPreventivas() {
        List<CopiaPreventiva> lista = new ArrayList<>();
        coletar(pastaDeDados.resolve(BancoSqlite.PASTA_ANTES_DA_ATUALIZACAO), false, lista);
        coletar(pastaDeDados.resolve(RestauracaoAgendada.PASTA_PREVENTIVA), true, lista);
        lista.sort(Comparator.comparing(CopiaPreventiva::feitaEm));
        return lista;
    }

    private static void coletar(Path pasta, boolean restauracao, List<CopiaPreventiva> lista) {
        if (!Files.isDirectory(pasta)) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(pasta)) {
            for (Path p : ds) {
                if (restauracao ? !Files.isDirectory(p) : !p.getFileName().toString().endsWith(".db")) {
                    continue; // só o que este aplicativo grava
                }
                lista.add(new CopiaPreventiva(p, restauracao, feitaEm(p), tamanhoTotal(p)));
            }
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível ler as cópias preventivas em " + pasta + " (" + e.getMessage() + ")");
        }
    }

    /** Data do nome (gravada em UTC); na falta, a da última modificação. */
    private static Instant feitaEm(Path p) throws IOException {
        java.util.regex.Matcher m = DATA_NO_NOME.matcher(p.getFileName().toString());
        if (m.find()) {
            try {
                return Instant.from(FORMATO_DO_NOME.parse(m.group(1)));
            } catch (java.time.DateTimeException e) {
                // usa a data do arquivo
            }
        }
        return Files.getLastModifiedTime(p).toInstant();
    }

    private static long tamanhoTotal(Path p) throws IOException {
        if (!Files.isDirectory(p)) {
            return Files.size(p);
        }
        try (var arquivos = Files.walk(p)) {
            long total = 0;
            for (Path f : (Iterable<Path>) arquivos::iterator) {
                if (Files.isRegularFile(f)) {
                    total += Files.size(f);
                }
            }
            return total;
        }
    }

    @Override
    public void apagarCopiaPreventiva(CopiaPreventiva copia) {
        Path p = copia.caminho().toAbsolutePath().normalize();
        Path dono = pastaDeDados.resolve(copia.antesDaRestauracao() ? RestauracaoAgendada.PASTA_PREVENTIVA
                : BancoSqlite.PASTA_ANTES_DA_ATUALIZACAO);
        if (!dono.equals(p.getParent())) {
            throw new IllegalArgumentException("não é uma cópia preventiva: " + p);
        }
        try {
            if (Files.isDirectory(p)) {
                try (var arquivos = Files.walk(p)) {
                    for (Path f : arquivos.sorted(Comparator.reverseOrder()).toList()) {
                        Files.delete(f);
                    }
                }
            } else {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível apagar a cópia preventiva " + p + " (" + e.getMessage() + ")");
        }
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
        try (InputStream in = Files.newInputStream(arquivo)) {
            return digest(in);
        }
    }

    /** Lê o fluxo até o fim (não o fecha). */
    private static Digest digest(InputStream in) throws IOException {
        MessageDigest sha = sha256();
        long total = 0;
        byte[] buf = new byte[BUFFER];
        int n;
        while ((n = in.read(buf)) > 0) {
            sha.update(buf, 0, n);
            total += n;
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
