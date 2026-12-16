package gestormaterias.dominio.materias;

/** Os nove campos corrigíveis aprovados (§6). Os demais não são editáveis diretamente. */
public enum CampoCorrigivel {
    NUMERO_GERAL("número geral"),
    NUMERO_MATERIA("número da matéria"),
    TIPO("tipo"),
    EMENTA("ementa"),
    AUTORES("autores"),
    POSICAO_SELO("posição, escala ou rotação do selo"),
    APARENCIA_SELO("modelo ou aparência do selo"),
    PDF_ORIGINAL("PDF original"),
    DATA_OFICIAL("data e hora oficial");

    private final String descricao;

    CampoCorrigivel(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
