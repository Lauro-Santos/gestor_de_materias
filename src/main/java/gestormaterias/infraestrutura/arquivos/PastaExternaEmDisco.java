package gestormaterias.infraestrutura.arquivos;

import gestormaterias.aplicacao.portas.ArquivosExternos;
import gestormaterias.dominio.ErroDeDominio;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Pasta externa no sistema de arquivos local (ou numa pasta de rede mapeada). */
public final class PastaExternaEmDisco implements ArquivosExternos {
    private static final int BUFFER = 64 * 1024;
    /** Nome dos temporários gravados por este adaptador: {@code .~<UUID>.tmp}. */
    private static final Pattern TEMPORARIO =
            Pattern.compile("\\.~[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.tmp");
    /** Temporários sendo gravados agora, neste processo: não são sobras. */
    private static final Set<Path> EM_GRAVACAO = ConcurrentHashMap.newKeySet();

    @Override
    public void exigirPastaUtilizavel(Path raiz) {
        if (raiz == null || !raiz.isAbsolute()) {
            throw new ErroDeDominio("informe o caminho completo da pasta");
        }
        if (!Files.isDirectory(raiz)) {
            throw new ErroDeDominio("a pasta não existe: " + raiz);
        }
        Path teste = null;
        try {
            teste = Files.createTempFile(raiz, ".gestor-teste-", ".tmp");
        } catch (IOException e) {
            throw new ErroDeDominio("não é possível gravar na pasta " + raiz + " (" + e.getClass().getSimpleName() + ")");
        } finally {
            if (teste != null) {
                try {
                    Files.deleteIfExists(teste);
                } catch (IOException ignorada) {
                    // arquivo de teste vazio e oculto; não impede o uso da pasta
                }
            }
        }
    }

    @Override
    public boolean disponivel(Path raiz) {
        return Files.isDirectory(raiz);
    }

    @Override
    public Optional<String> sha256(Path raiz, String caminho) {
        Path p = resolver(raiz, caminho);
        if (!Files.isRegularFile(p)) {
            return Optional.empty();
        }
        MessageDigest md = sha256();
        try (InputStream in = Files.newInputStream(p)) {
            byte[] b = new byte[BUFFER];
            for (int n; (n = in.read(b)) > 0; ) {
                md.update(b, 0, n);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(mensagem("ler", caminho, e), e);
        }
        return Optional.of(HexFormat.of().formatHex(md.digest()));
    }

    @Override
    public void gravar(Path raiz, String caminho, Path origem, String sha256Esperado) {
        Path destino = resolver(raiz, caminho);
        if (!Files.isDirectory(raiz)) {
            // Não recria a pasta: pode ser uma unidade de rede desconectada ou pasta movida.
            throw new IllegalStateException("a pasta externa não foi encontrada: " + raiz);
        }
        Path pasta = destino.getParent();
        Path temp = pasta.resolve(".~" + UUID.randomUUID() + ".tmp");
        EM_GRAVACAO.add(temp);
        try {
            Files.createDirectories(pasta);
            apagarSobras(pasta);
            MessageDigest md = sha256();
            try (InputStream in = Files.newInputStream(origem);
                    OutputStream out = Files.newOutputStream(temp, StandardOpenOption.CREATE_NEW)) {
                byte[] b = new byte[BUFFER];
                for (int n; (n = in.read(b)) > 0; ) {
                    md.update(b, 0, n);
                    out.write(b, 0, n);
                }
            }
            if (!HexFormat.of().formatHex(md.digest()).equals(sha256Esperado)) {
                throw new IllegalStateException("o documento guardado não confere com o SHA-256 registrado: " + sha256Esperado);
            }
            try (FileChannel canal = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                canal.force(true);
            }
            try {
                Files.move(temp, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, destino, StandardCopyOption.REPLACE_EXISTING);
            }
            sincronizarPasta(pasta);
        } catch (IOException e) {
            throw new UncheckedIOException(mensagem("gravar", caminho, e), e);
        } finally {
            EM_GRAVACAO.remove(temp);
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignorada) {
                // sobra um ".~*.tmp" oculto; não afeta a cópia e é apagado na próxima gravação na pasta
            }
        }
    }

    /**
     * Apaga, na pasta em que vai gravar, os temporários deste adaptador que sobraram de uma
     * gravação interrompida (queda de energia, encerramento forçado). Só apaga arquivos com o nome
     * exato dos temporários ({@code .~<UUID>.tmp}) que não estão sendo gravados neste processo; a
     * trava de instância garante que nenhum outro processo do aplicativo grava ao mesmo tempo. A
     * cópia que caiu fica pendente e é refeita na abertura, na mesma pasta, então a sobra é
     * apagada logo na reabertura. Falha ao apagar não impede a cópia.
     */
    private static void apagarSobras(Path pasta) {
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(pasta, ".~*.tmp")) {
            for (Path p : ds) {
                if (TEMPORARIO.matcher(p.getFileName().toString()).matches() && !EM_GRAVACAO.contains(p)
                        && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignorada) {
                        // fica para a próxima gravação nesta pasta
                    }
                }
            }
        } catch (IOException | java.nio.file.DirectoryIteratorException ignorada) {
            // não conseguir listar a pasta não impede a cópia
        }
    }

    @Override
    public void apagar(Path raiz, String caminho) {
        try {
            Files.deleteIfExists(resolver(raiz, caminho));
        } catch (IOException e) {
            throw new UncheckedIOException(mensagem("apagar", caminho, e), e);
        }
    }

    @Override
    public String afastar(Path raiz, String caminho) {
        int barra = caminho.lastIndexOf('/');
        String pasta = barra < 0 ? "" : caminho.substring(0, barra + 1);
        String nome = caminho.substring(barra + 1);
        int ponto = nome.lastIndexOf('.');
        String base = ponto < 0 ? nome : nome.substring(0, ponto);
        String ext = ponto < 0 ? "" : nome.substring(ponto);
        for (int i = 1; i < 1000; i++) {
            String novo = pasta + base + (i == 1 ? " (arquivo anterior)" : " (arquivo anterior " + i + ")") + ext;
            Path p = resolver(raiz, novo);
            if (Files.exists(p)) {
                continue;
            }
            try {
                Files.move(resolver(raiz, caminho), p); // sem substituir: nada é apagado
                return novo;
            } catch (java.nio.file.FileAlreadyExistsException corrida) {
                continue;
            } catch (IOException e) {
                throw new UncheckedIOException(mensagem("renomear", caminho, e), e);
            }
        }
        throw new IllegalStateException("não há nome livre para afastar " + caminho);
    }

    @Override
    public Path resolver(Path raiz, String caminho) {
        Path base = raiz.toAbsolutePath().normalize();
        Path p = base;
        for (String s : caminho.split("/")) {
            if (s.isEmpty() || s.equals(".") || s.equals("..") || s.contains("\\") || s.contains(":")) {
                throw new IllegalArgumentException("caminho externo inválido: " + caminho);
            }
            p = p.resolve(s);
        }
        p = p.normalize();
        if (!p.startsWith(base) || p.equals(base)) {
            throw new IllegalArgumentException("caminho externo fora da pasta: " + caminho);
        }
        return p;
    }

    private static String mensagem(String acao, String caminho, IOException e) {
        String causa = e instanceof AccessDeniedException || e instanceof FileSystemException fs
                        && fs.getReason() != null && fs.getReason().toLowerCase().contains("used by another process")
                ? "sem permissão ou arquivo aberto em outro programa"
                : e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        return "não foi possível " + acao + " " + caminho + " na pasta externa (" + causa + ")";
    }

    /** Grava no disco a entrada da pasta (Linux/macOS); no Windows não é suportado nem necessário. */
    private static void sincronizarPasta(Path pasta) {
        try (FileChannel canal = FileChannel.open(pasta, StandardOpenOption.READ)) {
            canal.force(true);
        } catch (IOException e) {
            // sem suporte no sistema
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
