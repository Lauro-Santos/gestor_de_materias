-- Verificações dos arquivos de backup (§10: integridade): cada leitura completa de um backup da
-- pasta, feita à mão ou periodicamente, com o resultado. Só cresce.

CREATE TABLE verificacoes_de_backup (
    seq            INTEGER PRIMARY KEY AUTOINCREMENT,
    backup_id      TEXT NOT NULL,
    arquivo        TEXT NOT NULL,
    verificado_em  TEXT NOT NULL,
    integro        INTEGER NOT NULL CHECK (integro IN (0, 1)),
    problema       TEXT,
    solicitado_por TEXT REFERENCES usuarios (id),          -- nulo: verificação periódica
    CHECK (integro = 1 OR problema IS NOT NULL)
) STRICT;

CREATE INDEX ix_verificacoes_de_backup ON verificacoes_de_backup (backup_id, seq);

CREATE TRIGGER tg_verificacoes_de_backup_sem_alteracao BEFORE UPDATE ON verificacoes_de_backup
BEGIN
    SELECT RAISE(ABORT, 'o histórico de verificações de backup não pode ser alterado');
END;

CREATE TRIGGER tg_verificacoes_de_backup_sem_exclusao BEFORE DELETE ON verificacoes_de_backup
BEGIN
    SELECT RAISE(ABORT, 'o histórico de verificações de backup não pode ser excluído');
END;
