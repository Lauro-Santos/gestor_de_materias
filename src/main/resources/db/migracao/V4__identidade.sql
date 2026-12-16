-- Usuários, permissões e auditoria (documento mestre, §7).
-- Como nas migrações anteriores, as regras críticas são repetidas aqui como defesa em
-- profundidade: nada é excluído, a auditoria é imutável e sempre resta um administrador ativo.

CREATE TABLE usuarios (
    id               TEXT PRIMARY KEY,
    login            TEXT NOT NULL,
    login_chave      TEXT NOT NULL UNIQUE,
    nome             TEXT NOT NULL,
    papel            TEXT NOT NULL CHECK (papel IN ('SUPORTE', 'ADMINISTRADOR', 'OPERADOR')),
    -- nomes das permissões separados por vírgula; vazio para suporte e administrador (têm todas)
    permissoes       TEXT NOT NULL DEFAULT '',
    ativo            INTEGER NOT NULL CHECK (ativo IN (0, 1)),
    senha            TEXT NOT NULL CHECK (senha LIKE '$argon2id$%'),
    trocar_senha     INTEGER NOT NULL CHECK (trocar_senha IN (0, 1)),
    criado_em        TEXT NOT NULL,
    alterado_em      TEXT NOT NULL,
    CHECK (papel = 'OPERADOR' OR permissoes = '')
);

CREATE TRIGGER tg_usuarios_sem_exclusao BEFORE DELETE ON usuarios
BEGIN
    SELECT RAISE(ABORT, 'usuários não podem ser excluídos; desative-os');
END;

CREATE TRIGGER tg_usuarios_identidade_imutavel BEFORE UPDATE OF id, login, login_chave, criado_em ON usuarios
WHEN NEW.id IS NOT OLD.id OR NEW.login IS NOT OLD.login OR NEW.login_chave IS NOT OLD.login_chave
     OR NEW.criado_em IS NOT OLD.criado_em
BEGIN
    SELECT RAISE(ABORT, 'identificador, login e data de criação do usuário não mudam');
END;

CREATE TRIGGER tg_usuarios_ultimo_administrador AFTER UPDATE OF ativo, papel ON usuarios
WHEN OLD.papel = 'ADMINISTRADOR' AND OLD.ativo = 1
     AND NOT EXISTS (SELECT 1 FROM usuarios WHERE papel = 'ADMINISTRADOR' AND ativo = 1)
BEGIN
    SELECT RAISE(ABORT, 'é preciso manter ao menos um administrador ativo');
END;

CREATE TABLE auditoria (
    seq              INTEGER PRIMARY KEY AUTOINCREMENT,  -- ordem de gravação
    id               TEXT NOT NULL UNIQUE,
    ocorrido_em      TEXT NOT NULL,                      -- data real (UTC), não editável
    usuario_id       TEXT REFERENCES usuarios (id),      -- nulo: ação do sistema ou login inexistente
    usuario_login    TEXT,                               -- login na época
    acao             TEXT NOT NULL,
    objeto           TEXT NOT NULL,
    objeto_id        TEXT,
    antes            TEXT,                               -- JSON simples {"campo": "valor"}
    depois           TEXT,
    motivo           TEXT,
    CHECK ((usuario_id IS NULL) = (usuario_login IS NULL))
);

CREATE INDEX ix_auditoria_objeto ON auditoria (objeto, objeto_id, seq);
CREATE INDEX ix_auditoria_usuario ON auditoria (usuario_id, seq);

CREATE TRIGGER tg_auditoria_sem_alteracao BEFORE UPDATE ON auditoria
BEGIN
    SELECT RAISE(ABORT, 'a auditoria não pode ser alterada');
END;

CREATE TRIGGER tg_auditoria_sem_exclusao BEFORE DELETE ON auditoria
BEGIN
    SELECT RAISE(ABORT, 'a auditoria não pode ser excluída');
END;
