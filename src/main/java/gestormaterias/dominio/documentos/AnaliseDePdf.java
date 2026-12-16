package gestormaterias.dominio.documentos;

/** O que se apurou ao abrir um PDF, antes de guardá-lo. */
public record AnaliseDePdf(int paginas, int assinaturas, Integer docMdp, boolean protegido) {
    public AnaliseDePdf {
        if (paginas <= 0 || assinaturas < 0) {
            throw new IllegalArgumentException("análise inválida");
        }
    }
}
