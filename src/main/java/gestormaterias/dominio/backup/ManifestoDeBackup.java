package gestormaterias.dominio.backup;

import gestormaterias.dominio.documentos.Documento;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Manifesto gravado dentro de cada backup (§10): identificação, versão do banco, impressão
 * digital SHA-256 do banco e de cada PDF, e em qual backup cada PDF está guardado.
 *
 * <p>Num completo, todos os PDFs estão nele mesmo. Num incremental, cada PDF está nele mesmo ou
 * no completo indicado em {@link #baseId}: a restauração de um incremental precisa só dele e
 * desse completo.
 *
 * <p>Gravado como texto simples, uma informação por linha, legível sem o aplicativo.
 */
public record ManifestoDeBackup(
        String id,
        TipoDeBackup tipo,
        Instant criadoEm,
        String baseId,
        int versaoDoBanco,
        String bancoSha256,
        long bancoTamanho,
        List<DocumentoNoBackup> documentos) {

    public static final String CABECALHO = "gestor-materias-backup 1";
    private static final Pattern ID = Pattern.compile("[0-9a-f-]{36}");

    /** Um PDF da guarda interna e o backup em que ele está. */
    public record DocumentoNoBackup(String hash, long tamanho, String origemId) {
        public DocumentoNoBackup {
            Documento.exigirHash(hash);
            if (tamanho <= 0) {
                throw new IllegalArgumentException("tamanho inválido");
            }
            Objects.requireNonNull(origemId, "origemId");
        }
    }

    public ManifestoDeBackup {
        exigirId(id);
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(criadoEm, "criadoEm");
        Documento.exigirHash(bancoSha256);
        if (bancoTamanho <= 0 || versaoDoBanco <= 0) {
            throw new IllegalArgumentException("dados do banco inválidos");
        }
        if ((tipo == TipoDeBackup.COMPLETO) != (baseId == null)) {
            throw new IllegalArgumentException("só o incremental tem backup de base");
        }
        if (baseId != null) {
            exigirId(baseId);
        }
        documentos = List.copyOf(documentos);
        Set<String> vistos = new HashSet<>();
        for (DocumentoNoBackup d : documentos) {
            if (!vistos.add(d.hash())) {
                throw new IllegalArgumentException("documento repetido no manifesto: " + d.hash());
            }
            if (!d.origemId().equals(id) && !d.origemId().equals(baseId)) {
                throw new IllegalArgumentException("documento guardado em outro backup: " + d.hash());
            }
        }
    }

    /** PDFs gravados dentro deste backup. */
    public List<DocumentoNoBackup> contidosAqui() {
        return documentos.stream().filter(d -> d.origemId().equals(id)).toList();
    }

    /** PDFs que a restauração lê do completo de base. */
    public List<DocumentoNoBackup> naBase() {
        return documentos.stream().filter(d -> !d.origemId().equals(id)).toList();
    }

    public long tamanhoDosDocumentosAqui() {
        return contidosAqui().stream().mapToLong(DocumentoNoBackup::tamanho).sum();
    }

    public String texto() {
        StringBuilder sb = new StringBuilder(CABECALHO).append('\n');
        sb.append("id=").append(id).append('\n');
        sb.append("tipo=").append(tipo.name()).append('\n');
        sb.append("criado_em=").append(criadoEm).append('\n');
        sb.append("base=").append(baseId == null ? "" : baseId).append('\n');
        sb.append("versao_do_banco=").append(versaoDoBanco).append('\n');
        sb.append("banco=").append(bancoSha256).append(' ').append(bancoTamanho).append('\n');
        for (DocumentoNoBackup d : documentos) {
            sb.append("documento=").append(d.hash()).append(' ').append(d.tamanho()).append(' ')
                    .append(d.origemId()).append('\n');
        }
        return sb.toString();
    }

    /** @throws BackupInvalido se o texto não for um manifesto válido */
    public static ManifestoDeBackup ler(String texto) {
        try {
            String[] linhas = texto.split("\n");
            if (linhas.length < 7 || !linhas[0].strip().equals(CABECALHO)) {
                throw new BackupInvalido("o arquivo não é um backup deste aplicativo, ou é de uma versão mais nova");
            }
            String id = valor(linhas[1], "id");
            TipoDeBackup tipo = TipoDeBackup.valueOf(valor(linhas[2], "tipo"));
            Instant criado = Instant.parse(valor(linhas[3], "criado_em"));
            String base = valor(linhas[4], "base");
            int versao = Integer.parseInt(valor(linhas[5], "versao_do_banco"));
            String[] banco = valor(linhas[6], "banco").split(" ");
            List<DocumentoNoBackup> docs = new ArrayList<>();
            for (int i = 7; i < linhas.length; i++) {
                if (linhas[i].isBlank()) {
                    continue;
                }
                String[] p = valor(linhas[i], "documento").split(" ");
                if (p.length != 3) {
                    throw new BackupInvalido("linha de documento inválida no manifesto");
                }
                docs.add(new DocumentoNoBackup(p[0], Long.parseLong(p[1]), p[2]));
            }
            if (banco.length != 2) {
                throw new BackupInvalido("linha do banco inválida no manifesto");
            }
            return new ManifestoDeBackup(id, tipo, criado, base.isEmpty() ? null : base, versao, banco[0],
                    Long.parseLong(banco[1]), docs);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new BackupInvalido("manifesto do backup inválido: " + e.getMessage());
        }
    }

    private static String valor(String linha, String chave) {
        String prefixo = chave + "=";
        if (!linha.startsWith(prefixo)) {
            throw new BackupInvalido("manifesto do backup inválido: esperado " + chave);
        }
        return linha.substring(prefixo.length()).strip();
    }

    private static void exigirId(String id) {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("identificador de backup inválido: " + id);
        }
    }
}
