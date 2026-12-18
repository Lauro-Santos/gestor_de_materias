package gestormaterias.aplicacao.relatorios;

/** Relatórios disponíveis (§11). */
public enum TipoDeRelatorio {
    LIVRO_GERAL("Livro geral de protocolos"),
    CANCELADAS("Matérias canceladas"),
    POR_TIPO("Matérias por tipo"),
    POR_AUTOR("Matérias por autor"),
    PRODUCAO_MENSAL("Produção mensal"),
    RESULTADO_DA_PESQUISA("Resultado da pesquisa"),
    CORRECOES("Correções de matérias"),
    REUTILIZACOES("Números escolhidos manualmente"),
    /** Só administrador e suporte; tem filtro próprio ({@link FiltroDoRelatorioDeAuditoria}). */
    AUDITORIA("Registro de auditoria");

    private final String titulo;

    TipoDeRelatorio(String titulo) {
        this.titulo = titulo;
    }

    public String titulo() {
        return titulo;
    }
}
