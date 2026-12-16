package gestormaterias.dominio.documentos;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Arquivo PDF guardado internamente, identificado pela impressão digital SHA-256 do conteúdo
 * (§5 e §14). Imutável: o mesmo conteúdo é guardado uma única vez e compartilhado por
 * rascunhos e versões de matérias.
 *
 * @param assinaturas quantidade de assinaturas digitais encontradas (sem validar se são válidas)
 * @param docMdp nível de permissão de alteração da assinatura certificadora (1, 2 ou 3), se houver
 * @param protegido o arquivo é criptografado (abre sem senha, mas com restrições do autor)
 */
public record Documento(String hash, long tamanho, int paginas, int assinaturas, Integer docMdp, boolean protegido,
        Instant recebidoEm) {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    public Documento {
        exigirHash(hash);
        if (tamanho <= 0 || paginas <= 0 || assinaturas < 0) {
            throw new IllegalArgumentException("dados do documento inválidos");
        }
        if (docMdp != null && (docMdp < 1 || docMdp > 3)) {
            throw new IllegalArgumentException("DocMDP inválido: " + docMdp);
        }
        Objects.requireNonNull(recebidoEm, "recebidoEm");
    }

    public static String exigirHash(String hash) {
        if (hash == null || !SHA256.matcher(hash).matches()) {
            throw new IllegalArgumentException("impressão digital SHA-256 inválida: " + hash);
        }
        return hash;
    }

    public boolean assinado() {
        return assinaturas > 0;
    }

    public Optional<Integer> nivelDocMdp() {
        return Optional.ofNullable(docMdp);
    }

    /** Ex.: "3 páginas, 2 assinaturas (certificação P2)". */
    public String resumo() {
        StringBuilder b = new StringBuilder();
        b.append(paginas).append(paginas == 1 ? " página" : " páginas");
        if (assinaturas > 0) {
            b.append(", ").append(assinaturas).append(assinaturas == 1 ? " assinatura" : " assinaturas");
            if (docMdp != null) {
                b.append(" (certificação P").append(docMdp).append(')');
            }
        } else {
            b.append(", sem assinatura");
        }
        if (protegido) {
            b.append(", protegido");
        }
        return b.toString();
    }

    /** Primeiros caracteres do hash, para exibição. */
    public static String abreviar(String hash) {
        return hash == null ? null : hash.substring(0, Math.min(12, hash.length()));
    }
}
