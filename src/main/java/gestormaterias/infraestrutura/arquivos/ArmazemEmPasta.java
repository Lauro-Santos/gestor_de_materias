package gestormaterias.infraestrutura.arquivos;

import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.PdfInvalido;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * Guarda os PDFs numa pasta interna, um arquivo por conteúdo: {@code <raiz>/ab/abcdef….pdf},
 * onde {@code abcdef…} é o SHA-256. Cópias em andamento ficam em {@code <raiz>/tmp/}, na mesma
 * unidade, para que a promoção seja uma renomeação atômica (§5).
 *
 * <p>Cada gravação é forçada para o disco antes da renomeação, para que uma queda de energia não
 * deixe arquivo definitivo incompleto. Os arquivos definitivos ficam marcados como somente
 * leitura.
 */
public final class ArmazemEmPasta implements ArmazemDeDocumentos {
    private static final int BUFFER = 64 * 1024;

    private final Path raiz;
    private final Path temporarios;
    private final long tamanhoMaximo;

    public ArmazemEmPasta(Path raiz, long tamanhoMaximo) {
        if (tamanhoMaximo <= 0) {
            throw new IllegalArgumentException("tamanho máximo inválido");
        }
        this.raiz = raiz.toAbsolutePath().normalize();
        this.temporarios = this.raiz.resolve("tmp");
        this.tamanhoMaximo = tamanhoMaximo;
        try {
            Files.createDirectories(temporarios);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível criar a pasta de documentos " + this.raiz, e);
        }
    }

    @Override
    public Recebido receber(Path origem) {
        Objects.requireNonNull(origem, "origem");
        if (!Files.isRegularFile(origem)) {
            throw new PdfInvalido("arquivo não encontrado: " + origem);
        }
        Path destino = temporarios.resolve(UUID.randomUUID() + ".parcial");
        MessageDigest sha = sha256();
        long total = 0;
        try (InputStream in = Files.newInputStream(origem);
                FileChannel canal = FileChannel.open(destino, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                OutputStream out = Channels.newOutputStream(canal)) {
            byte[] buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > tamanhoMaximo) {
                    throw new PdfInvalido("o arquivo passa do tamanho máximo de "
                            + (tamanhoMaximo / (1024 * 1024)) + " MB");
                }
                sha.update(buf, 0, n);
                out.write(buf, 0, n);
            }
            out.flush();
            canal.force(true);
        } catch (IOException | RuntimeException e) {
            apagar(destino);
            if (e instanceof RuntimeException re) {
                throw re;
            }
            throw new PdfInvalido("não foi possível ler o arquivo: " + e.getMessage());
        }
        if (total == 0) {
            apagar(destino);
            throw new PdfInvalido("o arquivo está vazio");
        }
        return new Recebido(HexFormat.of().formatHex(sha.digest()), total, destino);
    }

    @Override
    public Path novoTemporario() {
        return temporarios.resolve(UUID.randomUUID() + ".parcial");
    }

    @Override
    public Recebido adotar(Path temporario) {
        Path t = temporario.toAbsolutePath().normalize();
        if (!temporarios.equals(t.getParent())) {
            throw new IllegalArgumentException("arquivo fora da área temporária: " + temporario);
        }
        MessageDigest sha = sha256();
        long total = 0;
        try (FileChannel canal = FileChannel.open(t, StandardOpenOption.READ, StandardOpenOption.WRITE);
                InputStream in = Channels.newInputStream(canal)) {
            byte[] buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                sha.update(buf, 0, n);
            }
            canal.force(true);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível ler o arquivo gerado", e);
        }
        return new Recebido(HexFormat.of().formatHex(sha.digest()), total, t);
    }

    @Override
    public Path previa(String nome) {
        Path pasta = raiz.resolve("previas");
        try {
            Files.createDirectories(pasta);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível criar a pasta de prévias", e);
        }
        String limpo = nome.replaceAll("[^A-Za-z0-9._-]", "_");
        return pasta.resolve(limpo);
    }

    @Override
    public void promover(Recebido recebido) {
        Path definitivo = caminho(recebido.hash());
        try {
            if (Files.exists(definitivo)) {
                apagar(recebido.temporario()); // mesmo conteúdo já guardado
                return;
            }
            Files.createDirectories(definitivo.getParent());
            try {
                Files.move(recebido.temporario(), definitivo, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                throw new IllegalStateException("a pasta de documentos não permite renomeação atômica", e);
            }
            sincronizarPasta(definitivo.getParent());
            definitivo.toFile().setReadOnly();
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível guardar o documento", e);
        }
    }

    @Override
    public void descartar(Recebido recebido) {
        if (recebido != null) {
            apagar(recebido.temporario());
        }
    }

    @Override
    public Path caminho(String hash) {
        Documento.exigirHash(hash);
        return raiz.resolve(hash.substring(0, 2)).resolve(hash + ".pdf");
    }

    @Override
    public void conferir(String hash) {
        Path arquivo = caminho(hash);
        MessageDigest sha = sha256();
        try (InputStream in = Files.newInputStream(arquivo)) {
            byte[] buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
            }
        } catch (NoSuchFileException e) {
            throw new IllegalStateException("o PDF guardado não foi encontrado: " + arquivo, e);
        } catch (IOException e) {
            throw new IllegalStateException("não foi possível ler o PDF guardado: " + arquivo, e);
        }
        if (!HexFormat.of().formatHex(sha.digest()).equals(hash)) {
            throw new IllegalStateException("o PDF guardado foi alterado fora do sistema: " + arquivo);
        }
    }

    @Override
    public int limparTemporarios() {
        int apagados = 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(temporarios, "*.parcial")) {
            for (Path p : ds) {
                if (apagar(p)) {
                    apagados++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível limpar a pasta temporária de documentos", e);
        }
        return apagados;
    }

    private static boolean apagar(Path p) {
        try {
            return Files.deleteIfExists(p);
        } catch (IOException e) {
            return false; // sobra na pasta temporária; é apagado na próxima abertura
        }
    }

    /** Grava no disco a entrada da pasta (Linux/macOS). No Windows, abrir pasta não é permitido. */
    private static void sincronizarPasta(Path pasta) {
        try (FileChannel canal = FileChannel.open(pasta, StandardOpenOption.READ)) {
            canal.force(true);
        } catch (IOException e) {
            // Sem suporte no sistema: a renomeação já é durável no NTFS após o retorno.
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
