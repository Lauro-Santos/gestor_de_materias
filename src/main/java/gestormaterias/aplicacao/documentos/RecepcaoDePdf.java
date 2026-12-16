package gestormaterias.aplicacao.documentos;

import gestormaterias.aplicacao.portas.AnalisadorDePdf;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.aplicacao.portas.GeradorDeSelo;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.DocumentoDuplicado;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.DadosDoComprovante;
import gestormaterias.dominio.selo.FormaDeEntrega;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Entrada de PDFs no sistema, comum à importação (rascunho) e à correção do PDF original.
 *
 * <p>Ordem: copiar para a área interna calculando o SHA-256 ({@link #copiar}); conferir
 * duplicidade; analisar a cópia e torná-la definitiva ({@link #guardar}); registrar no banco
 * dentro da transação da operação. A cópia temporária deve ser descartada no fim, em
 * qualquer caso ({@link #descartar}); depois da promoção isso não tem efeito.
 */
public final class RecepcaoDePdf {
    private final ArmazemDeDocumentos armazem;
    private final AnalisadorDePdf analisador;
    private final Relogio relogio;
    private final GeradorDeSelo gerador;
    private final CalendarioInstitucional calendario;

    public RecepcaoDePdf(ArmazemDeDocumentos armazem, AnalisadorDePdf analisador, GeradorDeSelo gerador,
            Relogio relogio, CalendarioInstitucional calendario) {
        this.armazem = Objects.requireNonNull(armazem);
        this.analisador = Objects.requireNonNull(analisador);
        this.gerador = Objects.requireNonNull(gerador);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
    }

    // ------------------------------------------------------------------ emissão

    /**
     * Forma de entrega para o PDF original (§4). PDF assinado ou protegido pelo autor recebe
     * comprovante separado: sem o validador de assinaturas (DSS), não há como confirmar que o
     * selo seria aceito, e o documento não pode ser comprometido.
     */
    public static FormaDeEntrega formaPara(Documento original) {
        return original.assinado() || original.protegido() ? FormaDeEntrega.COMPROVANTE : FormaDeEntrega.SELO;
    }

    /** O que o selo e o comprovante mostram. */
    public record DadosDaEmissao(String protocoloGeral, String identificacao, String tipoNome, Instant dataOficial,
            String ementa, List<String> autores, String nomeArquivo) {}

    /**
     * Gera, confere e guarda o PDF protocolado: o original com selo ou o comprovante. Sempre a
     * partir do original guardado, nunca sobre um selo anterior (§6). Devolve o documento ainda
     * não registrado no banco.
     */
    public Documento emitir(Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao dados) {
        armazem.conferir(original.hash());
        Path temporario = armazem.novoTemporario();
        Recebido gerado = null;
        try {
            gerarEm(temporario, original, selo, dados, false);
            gerado = armazem.adotar(temporario);
            return guardar(gerado);
        } finally {
            if (gerado != null) {
                armazem.descartar(gerado);
            } else {
                try {
                    java.nio.file.Files.deleteIfExists(temporario);
                } catch (java.io.IOException e) {
                    // sobra na área temporária; é apagado na próxima abertura
                }
            }
        }
    }

    /** Prévia (não oficial) do que será emitido, num arquivo que pode ser aberto e sobrescrito. */
    public Path previa(String nome, Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao dados) {
        Path destino = armazem.previa(nome);
        gerarEm(destino, original, selo, dados, true);
        return destino;
    }

    private void gerarEm(Path destino, Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao d, boolean previa) {
        String dataHora = calendario.local(d.dataOficial()).format(DATA_HORA);
        if (formaPara(original) == FormaDeEntrega.SELO) {
            gerador.selar(armazem.caminho(original.hash()), destino, selo,
                    new ConteudoDoSelo(d.protocoloGeral(), d.identificacao(), dataHora));
        } else {
            gerador.comprovante(destino, new DadosDoComprovante(d.protocoloGeral(), d.identificacao(), d.tipoNome(),
                    dataHora, d.ementa(), d.autores(), d.nomeArquivo(), original.hash(), original.paginas(),
                    original.assinaturas()), previa);
        }
    }

    public Recebido copiar(Path arquivo) {
        return armazem.receber(arquivo);
    }

    /** Analisa a cópia (não o arquivo do usuário, que pode mudar) e a torna definitiva. */
    public Documento guardar(Recebido recebido) {
        AnaliseDePdf a = analisador.analisar(recebido.temporario());
        armazem.promover(recebido);
        return new Documento(recebido.hash(), recebido.tamanho(), a.paginas(), a.assinaturas(), a.docMdp(),
                a.protegido(), relogio.agora());
    }

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");

    public void descartar(Recebido recebido) {
        armazem.descartar(recebido);
    }

    public ArmazemDeDocumentos armazem() {
        return armazem;
    }

    /**
     * Bloqueia PDF idêntico ao original de uma matéria vigente (§8, AC04), sem exceção no fluxo
     * normal. Matéria cancelada não conta. O banco tem a mesma proteção (tabela
     * {@code documentos_vigentes}).
     *
     * @param propriaMateriaId matéria em correção, que não conta como duplicidade de si mesma
     */
    public static void exigirSemDuplicidade(Repositorios r, String hash, String propriaMateriaId) {
        r.materias().vigenteComDocumento(hash)
                .filter(m -> !m.id().equals(propriaMateriaId))
                .ifPresent(RecepcaoDePdf::recusar);
    }

    private static void recusar(Materia m) {
        throw new DocumentoDuplicado(m.id(), m.vigente().identificacao(), m.vigente().protocoloGeral());
    }
}
