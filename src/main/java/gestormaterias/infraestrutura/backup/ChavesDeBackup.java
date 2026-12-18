package gestormaterias.infraestrutura.backup;

import gestormaterias.infraestrutura.backup.CifraDeBackup.Chave;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Arquivo {@value #ARQUIVO} na pasta de dados, com as chaves derivadas das senhas do backup: a
 * atual, usada nos backups automáticos sem pedir a senha a ninguém, e as anteriores, para que os
 * backups feitos antes de uma troca de senha (ou em outro computador, depois de abertos com a
 * senha) continuem restauráveis neste computador.
 *
 * <p>Fica fora do banco de propósito: assim nenhum backup leva a própria chave. Quem tiver acesso
 * à pasta de dados já tem acesso ao banco e aos PDFs; a criptografia protege a cópia que sai do
 * computador (pendrive, disco externo, pasta de rede).
 *
 * <pre>
 * gestor-materias-chaves-de-backup 1
 * atual=&lt;id&gt;
 * chave=&lt;id&gt; &lt;m&gt; &lt;t&gt; &lt;p&gt; &lt;verificador&gt; &lt;chave&gt; &lt;definida em&gt;
 * </pre>
 */
final class ChavesDeBackup {
    static final String ARQUIVO = "backup.chave";
    private static final String CABECALHO = "gestor-materias-chaves-de-backup 1";
    private static final Base64.Encoder B64 = Base64.getEncoder();
    private static final Base64.Decoder B64D = Base64.getDecoder();

    record Registrada(Chave chave, Instant definidaEm) {
    }

    private final Path arquivo;
    private final Map<String, Registrada> chaves = new LinkedHashMap<>();
    private String atual;

    ChavesDeBackup(Path pastaDeDados) {
        this.arquivo = pastaDeDados.resolve(ARQUIVO);
        ler();
    }

    synchronized Optional<Registrada> atual() {
        return Optional.ofNullable(atual).map(chaves::get);
    }

    synchronized Optional<Chave> porId(String id) {
        return Optional.ofNullable(chaves.get(id)).map(Registrada::chave);
    }

    /** Guarda uma chave anterior (aberta com a senha), sem mudar a atual. */
    synchronized void guardar(Chave chave, Instant quando) {
        if (chaves.containsKey(chave.id())) {
            return;
        }
        Map<String, Registrada> novas = new LinkedHashMap<>(chaves);
        novas.put(chave.id(), new Registrada(chave, quando));
        gravar(novas, atual);
        chaves.put(chave.id(), novas.get(chave.id()));
    }

    /** Torna a chave a atual, guardando a anterior. */
    synchronized void definir(Chave chave, Instant quando) {
        Map<String, Registrada> novas = new LinkedHashMap<>(chaves);
        novas.put(chave.id(), new Registrada(chave, quando));
        gravar(novas, chave.id());
        chaves.clear();
        chaves.putAll(novas);
        atual = chave.id();
    }

    private void ler() {
        if (!Files.exists(arquivo)) {
            return;
        }
        List<String> linhas;
        try {
            linhas = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível ler o arquivo de chaves do backup " + arquivo, e);
        }
        if (linhas.isEmpty() || !linhas.get(0).equals(CABECALHO)) {
            throw new IllegalStateException("arquivo de chaves do backup em formato desconhecido: " + arquivo);
        }
        String marcado = null;
        for (String l : linhas.subList(1, linhas.size())) {
            if (l.isBlank()) {
                continue;
            }
            if (l.startsWith("atual=")) {
                marcado = l.substring(6);
            } else if (l.startsWith("chave=")) {
                String[] c = l.substring(6).split(" ");
                try {
                    Chave k = new Chave(new Argon2idSenhas.Parametros(Integer.parseInt(c[1]), Integer.parseInt(c[2]),
                            Integer.parseInt(c[3])), HexFormat.of().parseHex(c[0]), B64D.decode(c[4]),
                            B64D.decode(c[5]));
                    chaves.put(k.id(), new Registrada(k, Instant.parse(c[6])));
                } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException | DateTimeParseException e) {
                    throw new IllegalStateException("arquivo de chaves do backup danificado: " + arquivo, e);
                }
            } else {
                throw new IllegalStateException("arquivo de chaves do backup danificado: " + arquivo);
            }
        }
        if (marcado != null && !chaves.containsKey(marcado)) {
            throw new IllegalStateException("arquivo de chaves do backup danificado: " + arquivo);
        }
        atual = marcado;
    }

    /** Só o usuário do sistema operacional que roda o aplicativo lê o arquivo (onde houver permissões POSIX). */
    private static void somenteODono(Path p) throws IOException {
        if (Files.getFileStore(p).supportsFileAttributeView(PosixFileAttributeView.class)) {
            Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rw-------"));
        }
    }

    private void gravar(Map<String, Registrada> novas, String novaAtual) {
        List<String> linhas = new ArrayList<>();
        linhas.add(CABECALHO);
        if (novaAtual != null) {
            linhas.add("atual=" + novaAtual);
        }
        for (Registrada r : novas.values()) {
            Chave k = r.chave();
            linhas.add("chave=" + k.id() + " " + k.kdf().memoriaKiB() + " " + k.kdf().iteracoes() + " "
                    + k.kdf().paralelismo() + " " + B64.encodeToString(k.verificador()) + " "
                    + B64.encodeToString(k.mestra()) + " " + r.definidaEm());
        }
        Path tmp = arquivo.resolveSibling(ARQUIVO + ".novo");
        try {
            Files.deleteIfExists(tmp);
            Files.createFile(tmp);
            somenteODono(tmp);
            try (FileChannel canal = FileChannel.open(tmp, StandardOpenOption.WRITE);
                    OutputStream out = Channels.newOutputStream(canal)) {
                out.write((String.join("\n", linhas) + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
                canal.force(true);
            }
            BackupEmZip.mover(tmp, arquivo);
        } catch (IOException e) {
            BackupEmZip.apagar(tmp);
            throw new UncheckedIOException("não foi possível gravar o arquivo de chaves do backup " + arquivo, e);
        }
    }
}
