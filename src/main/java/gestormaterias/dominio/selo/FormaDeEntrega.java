package gestormaterias.dominio.selo;

/**
 * Como a matéria protocolada é entregue (§4).
 *
 * <p>APROVADO: PDF assinado que não aceita o selo recebe comprovante separado e é entregue sem
 * alteração. A validação das assinaturas (DSS) decide se o selo é aceito; PDF protegido e
 * certificação P1 ou P2 recebem comprovante direto.
 */
public enum FormaDeEntrega {
    SELO("PDF com selo"),
    COMPROVANTE("PDF original intacto + comprovante separado");

    private final String descricao;

    FormaDeEntrega(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
