package gestormaterias.dominio.selo;

/**
 * Como a matéria protocolada é entregue (§4).
 *
 * <p>APROVADO: PDF assinado que não aceita o selo recebe comprovante separado e é entregue sem
 * alteração. REFERÊNCIA: enquanto a validação de assinaturas (DSS) não estiver implementada, a
 * compatibilidade não pode ser confirmada, então todo PDF assinado — e todo PDF protegido pelo
 * autor contra alterações — recebe comprovante.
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
