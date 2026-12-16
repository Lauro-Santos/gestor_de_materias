package gestormaterias.aplicacao.documentos;

import gestormaterias.aplicacao.portas.AnalisadorDePdf;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.DocumentoDuplicado;
import gestormaterias.dominio.materias.Materia;
import java.nio.file.Path;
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

    public RecepcaoDePdf(ArmazemDeDocumentos armazem, AnalisadorDePdf analisador, Relogio relogio) {
        this.armazem = Objects.requireNonNull(armazem);
        this.analisador = Objects.requireNonNull(analisador);
        this.relogio = Objects.requireNonNull(relogio);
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
