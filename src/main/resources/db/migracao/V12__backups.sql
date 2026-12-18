-- Histórico das execuções de backup (§10). Os backups em si ficam no destino escolhido;
-- aqui fica o que foi feito, quando e com qual resultado, para notificar falhas e atrasos.

CREATE TABLE backups (
    seq            INTEGER PRIMARY KEY AUTOINCREMENT,
    backup_id      TEXT,                                   -- nulo: falhou antes de gravar
    tipo           TEXT NOT NULL CHECK (tipo IN ('COMPLETO', 'INCREMENTAL')),
    base_id        TEXT,
    destino        TEXT NOT NULL,
    arquivo        TEXT,
    iniciado_em    TEXT NOT NULL,
    concluido_em   TEXT NOT NULL,
    estado         TEXT NOT NULL CHECK (estado IN ('CONCLUIDO', 'FALHOU')),
    tamanho        INTEGER NOT NULL CHECK (tamanho >= 0),
    documentos     INTEGER NOT NULL CHECK (documentos >= 0),
    mensagem       TEXT,
    solicitado_por TEXT REFERENCES usuarios (id),          -- nulo: backup automático
    CHECK (estado = 'FALHOU' OR (backup_id IS NOT NULL AND arquivo IS NOT NULL)),
    CHECK (estado = 'CONCLUIDO' OR mensagem IS NOT NULL)
) STRICT;

CREATE INDEX ix_backups_estado ON backups (estado, seq);

CREATE TRIGGER tg_backups_sem_alteracao BEFORE UPDATE ON backups
BEGIN
    SELECT RAISE(ABORT, 'o histórico de backups não pode ser alterado');
END;

CREATE TRIGGER tg_backups_sem_exclusao BEFORE DELETE ON backups
BEGIN
    SELECT RAISE(ABORT, 'o histórico de backups não pode ser excluído');
END;
