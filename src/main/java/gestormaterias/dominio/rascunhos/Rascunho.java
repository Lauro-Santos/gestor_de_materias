package gestormaterias.dominio.rascunhos;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Preparação de uma matéria a partir de um PDF importado (§6). Não é protocolo: não consome
 * número, não entra em relatórios oficiais e não gera cópia externa. Pode ficar incompleto e
 * ser retomado depois, sem prazo.
 *
 * <p>Os dados só são conferidos por completo (tipo e autores ativos, do exercício) no
 * protocolo. Aqui valem apenas limites de tamanho e autores sem repetição.
 */
public final class Rascunho {
    public static final int MAX_NOME_ARQUIVO = 255;

    private final String id;
    private final String documentoHash;
    private final String nomeArquivo;
    private String tipoId;
    private String ementa;
    private List<String> autorIds;
    private EstadoRascunho estado;
    private String materiaId;
    private final String criadoPor;
    private final Instant criadoEm;
    private Instant alteradoEm;
    private ConfiguracaoDoSelo selo;

    private Rascunho(String id, String documentoHash, String nomeArquivo, String tipoId, String ementa,
            List<String> autorIds, EstadoRascunho estado, String materiaId, String criadoPor, Instant criadoEm,
            Instant alteradoEm, ConfiguracaoDoSelo selo) {
        this.id = Objects.requireNonNull(id, "id");
        this.documentoHash = Documento.exigirHash(documentoHash);
        this.nomeArquivo = nomeDoArquivo(nomeArquivo);
        this.estado = Objects.requireNonNull(estado, "estado");
        this.materiaId = materiaId;
        this.criadoPor = Objects.requireNonNull(criadoPor, "criadoPor");
        this.criadoEm = Objects.requireNonNull(criadoEm, "criadoEm");
        this.alteradoEm = Objects.requireNonNull(alteradoEm, "alteradoEm");
        this.selo = Objects.requireNonNull(selo, "selo");
        if ((estado == EstadoRascunho.PROTOCOLADO) != (materiaId != null)) {
            throw new IllegalArgumentException("rascunho protocolado sem matéria, ou o contrário: " + id);
        }
        definir(tipoId, ementa, autorIds);
    }

    public static Rascunho novo(String id, String documentoHash, String nomeArquivo, String criadoPor, Instant em) {
        return new Rascunho(id, documentoHash, nomeArquivo, null, null, List.of(), EstadoRascunho.ABERTO, null,
                criadoPor, em, em, ConfiguracaoDoSelo.PADRAO);
    }

    public static Rascunho reconstituir(String id, String documentoHash, String nomeArquivo, String tipoId,
            String ementa, List<String> autorIds, EstadoRascunho estado, String materiaId, String criadoPor,
            Instant criadoEm, Instant alteradoEm, ConfiguracaoDoSelo selo) {
        return new Rascunho(id, documentoHash, nomeArquivo, tipoId, ementa, autorIds, estado, materiaId, criadoPor,
                criadoEm, alteradoEm, selo);
    }

    /** Guarda os dados em preparação. Campos vazios ficam em branco (rascunho incompleto). */
    public void atualizar(String tipoId, String ementa, List<String> autorIds, Instant em) {
        exigirAberto();
        definir(tipoId, ementa, autorIds);
        this.alteradoEm = Objects.requireNonNull(em);
    }

    /** Modelo e posição do selo (sem efeito se o PDF receber comprovante). */
    public void definirSelo(ConfiguracaoDoSelo selo, int paginasDoPdf, Instant em) {
        exigirAberto();
        selo.exigirPaginas(paginasDoPdf);
        this.selo = selo;
        this.alteradoEm = Objects.requireNonNull(em);
    }

    public void descartar(Instant em) {
        exigirAberto();
        this.estado = EstadoRascunho.DESCARTADO;
        this.alteradoEm = Objects.requireNonNull(em);
    }

    public void marcarProtocolado(String materiaId, Instant em) {
        exigirAberto();
        this.materiaId = Objects.requireNonNull(materiaId);
        this.estado = EstadoRascunho.PROTOCOLADO;
        this.alteradoEm = Objects.requireNonNull(em);
    }

    public void exigirAberto() {
        if (estado != EstadoRascunho.ABERTO) {
            throw new ErroDeDominio(estado == EstadoRascunho.PROTOCOLADO
                    ? "este rascunho já foi protocolado"
                    : "este rascunho foi descartado");
        }
    }

    private void definir(String tipoId, String ementa, List<String> autorIds) {
        this.tipoId = tipoId == null || tipoId.isBlank() ? null : tipoId;
        this.ementa = Textos.opcional(ementa, "ementa", VersaoDaMateria.MAX_EMENTA);
        List<String> ids = autorIds == null ? List.of() : List.copyOf(autorIds);
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new ErroDeDominio("um autor foi informado mais de uma vez");
        }
        this.autorIds = ids;
    }

    /** Só o nome, sem pastas; limpo para exibição. */
    public static String nomeDoArquivo(String nome) {
        String limpo = Textos.limpar(nome);
        if (limpo == null || limpo.isEmpty()) {
            return "documento.pdf";
        }
        int barra = Math.max(limpo.lastIndexOf('/'), limpo.lastIndexOf('\\'));
        limpo = limpo.substring(barra + 1).replaceAll("\\p{Cc}", "");
        if (limpo.isEmpty()) {
            return "documento.pdf";
        }
        return limpo.length() > MAX_NOME_ARQUIVO ? limpo.substring(0, MAX_NOME_ARQUIVO) : limpo;
    }

    public String id() { return id; }
    public String documentoHash() { return documentoHash; }
    public String nomeArquivo() { return nomeArquivo; }
    public Optional<String> tipoId() { return Optional.ofNullable(tipoId); }
    public Optional<String> ementa() { return Optional.ofNullable(ementa); }
    public List<String> autorIds() { return autorIds; }
    public EstadoRascunho estado() { return estado; }
    public Optional<String> materiaId() { return Optional.ofNullable(materiaId); }
    public String criadoPor() { return criadoPor; }
    public Instant criadoEm() { return criadoEm; }
    public Instant alteradoEm() { return alteradoEm; }
    public ConfiguracaoDoSelo selo() { return selo; }
}
