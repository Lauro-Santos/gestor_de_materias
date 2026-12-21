package gestormaterias.dominio.auditoria;

/** Ações registradas na auditoria (§7, RF083). Consultas não são registradas. */
public enum AcaoAuditada {
    CONFIGURACAO_INICIAL("configuração inicial"),
    ENTRADA("entrada no sistema"),
    ENTRADA_RECUSADA("entrada recusada"),
    REAUTENTICACAO_RECUSADA("senha de confirmação incorreta"),
    CONTA_BLOQUEADA("conta bloqueada por senhas erradas"),
    CONTA_DESBLOQUEADA("conta desbloqueada"),
    SENHA_ALTERADA("senha alterada pelo próprio usuário"),
    SENHA_REDEFINIDA("senha redefinida"),
    USUARIO_CRIADO("usuário criado"),
    USUARIO_ALTERADO("usuário alterado"),
    USUARIO_ATIVADO("usuário ativado"),
    USUARIO_DESATIVADO("usuário desativado"),
    TIPO_CADASTRADO("tipo de matéria cadastrado"),
    TIPO_ALTERADO("tipo de matéria alterado"),
    TIPO_ATIVADO("tipo de matéria ativado"),
    TIPO_DESATIVADO("tipo de matéria desativado"),
    TIPO_EXCLUIDO("tipo de matéria nunca usado excluído"),
    AUTOR_CADASTRADO("autor cadastrado"),
    AUTOR_ALTERADO("autor alterado"),
    AUTOR_ATIVADO("autor ativado"),
    AUTOR_DESATIVADO("autor desativado"),
    AUTOR_EXCLUIDO("autor nunca usado excluído"),
    AUTOR_COPIADO("autor copiado de outro exercício"),
    RASCUNHO_CRIADO("PDF importado (rascunho criado)"),
    RASCUNHO_DESCARTADO("rascunho descartado"),
    MATERIA_PROTOCOLADA("matéria protocolada"),
    MATERIA_CORRIGIDA("matéria corrigida"),
    MATERIA_CANCELADA("matéria cancelada"),
    DADOS_INSTITUCIONAIS_ALTERADOS("dados da Câmara alterados"),
    PASTA_EXTERNA_CONFIGURADA("pasta externa configurada"),
    COPIA_EXTERNA_RESTAURADA("cópia externa restaurada"),
    RESERVAS_DESCARTADAS("reservas pendentes descartadas na abertura"),
    PASTA_DE_BACKUP_CONFIGURADA("pasta de backup configurada"),
    BACKUP_REALIZADO("backup realizado"),
    BACKUPS_REMOVIDOS("backups antigos removidos pela retenção"),
    RESTAURACAO_AGENDADA("restauração de backup agendada"),
    RESTAURACAO_CANCELADA("restauração de backup cancelada"),
    BACKUP_RESTAURADO("backup restaurado"),
    SENHA_DO_BACKUP_DEFINIDA("senha do backup definida"),
    POLITICA_DE_BACKUP_CONFIGURADA("regra de backup configurada"),
    BACKUP_COM_PROBLEMA("backup com problema na verificação"),
    COPIAS_PREVENTIVAS_REMOVIDAS("cópias preventivas antigas do banco removidas"),
    LIMIAR_DE_SEMELHANCA_CONFIGURADO("nota mínima do alerta de ementas semelhantes configurada"),
    EXERCICIO_CONFIRMADO("data e hora do computador confirmadas para o primeiro protocolo do exercício"),
    FUSO_INSTITUCIONAL_CONFIGURADO("fuso horário da Câmara configurado"),
    ACERTO_DO_RELOGIO_RECONHECIDO("acerto do relógio do computador reconhecido"),
    CODIGO_DE_RECUPERACAO_GERADO("código de recuperação de acesso gerado"),
    ACESSO_RECUPERADO("acesso recuperado com o código de recuperação"),
    RECUPERACAO_RECUSADA("recuperação de acesso recusada"),
    LEI_CADASTRADA("lei cadastrada no acervo"),
    LEI_ALTERADA("lei do acervo alterada"),
    LEI_EXCLUIDA("lei excluída do acervo"),
    LEIS_IMPORTADAS("leis importadas de planilha para o acervo"),
    TIPO_COMPARA_COM_LEIS("comparação do tipo com as leis do acervo alterada"),
    DIAGNOSTICO_EXECUTADO("diagnóstico técnico executado");

    private final String descricao;

    AcaoAuditada(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
