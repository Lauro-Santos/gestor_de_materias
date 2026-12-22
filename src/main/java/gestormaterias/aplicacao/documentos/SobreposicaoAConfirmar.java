package gestormaterias.aplicacao.documentos;

import gestormaterias.dominio.ErroDeDominio;

/** Alerta de conteúdo visível sob o selo; exige revisão explícita antes de emitir. */
public final class SobreposicaoAConfirmar extends ErroDeDominio {
    private static final long serialVersionUID = 1L;
    private final transient SobreposicaoDoSelo sobreposicao;

    public SobreposicaoAConfirmar(SobreposicaoDoSelo sobreposicao) {
        super("possível conteúdo coberto pelo selo (" + sobreposicao.resumo()
                + "); confira o PDF e ajuste a posição ou confirme conscientemente");
        this.sobreposicao = sobreposicao;
    }

    public SobreposicaoDoSelo sobreposicao() {
        return sobreposicao;
    }
}
