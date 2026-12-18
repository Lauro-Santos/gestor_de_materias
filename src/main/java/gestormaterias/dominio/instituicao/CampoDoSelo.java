package gestormaterias.dominio.instituicao;

/** Campos opcionais do selo (§4): o que a Câmara escolhe mostrar, além dos essenciais. */
public enum CampoDoSelo {
    INSTITUICAO("nome da instituição"),
    DEPARTAMENTO("departamento"),
    MUNICIPIO("município/UF"),
    CNPJ("CNPJ"),
    TEXTO_LIVRE("texto livre");

    private final String descricao;

    CampoDoSelo(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
