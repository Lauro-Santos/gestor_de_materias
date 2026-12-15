-- Cadastros de tipos de matéria e autores (documento mestre, §3 e §14).
-- As colunas *_chave guardam o texto sem acentos, em minúsculas e com espaços normalizados,
-- calculado pelo aplicativo, para impedir duplicidades como "José" e "JOSE".

CREATE TABLE tipos_materia (
    id          TEXT PRIMARY KEY,
    nome        TEXT NOT NULL CHECK (length(trim(nome)) > 0),
    nome_chave  TEXT NOT NULL,
    sigla       TEXT CHECK (sigla IS NULL OR length(trim(sigla)) > 0),
    sigla_chave TEXT,
    descricao   TEXT,
    ativo       INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
    criado_em   TEXT NOT NULL,
    alterado_em TEXT NOT NULL,
    CHECK ((sigla IS NULL) = (sigla_chave IS NULL))
) STRICT;

CREATE UNIQUE INDEX ux_tipos_materia_nome ON tipos_materia (nome_chave);
CREATE UNIQUE INDEX ux_tipos_materia_sigla ON tipos_materia (sigla_chave) WHERE sigla_chave IS NOT NULL;

CREATE TRIGGER tg_tipos_materia_sem_exclusao
BEFORE DELETE ON tipos_materia
BEGIN
    SELECT RAISE(ABORT, 'tipos de matéria não podem ser excluídos; desative-os');
END;

-- sequencias.tipo_id foi criada em V1 sem chave estrangeira; o SQLite não permite acrescentá-la
-- sem recriar a tabela, então a referência é garantida por gatilho.
CREATE TRIGGER tg_sequencias_tipo_existente
BEFORE INSERT ON sequencias
WHEN NEW.tipo_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM tipos_materia WHERE id = NEW.tipo_id)
BEGIN
    SELECT RAISE(ABORT, 'tipo de matéria inexistente');
END;

CREATE TABLE autores (
    id           TEXT PRIMARY KEY,
    exercicio    INTEGER NOT NULL CHECK (exercicio BETWEEN 1900 AND 9999),
    nome         TEXT NOT NULL CHECK (length(trim(nome)) > 0),
    nome_chave   TEXT NOT NULL,
    natureza     TEXT NOT NULL CHECK (natureza IN ('PESSOA', 'ORGAO')),
    ativo        INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
    copiado_de   TEXT REFERENCES autores (id),
    criado_em    TEXT NOT NULL,
    alterado_em  TEXT NOT NULL
) STRICT;

CREATE UNIQUE INDEX ux_autores_nome ON autores (exercicio, nome_chave);
CREATE INDEX ix_autores_exercicio ON autores (exercicio, ativo);

CREATE TRIGGER tg_autores_exercicio_imutavel
BEFORE UPDATE OF exercicio, copiado_de, criado_em ON autores
BEGIN
    SELECT RAISE(ABORT, 'exercício e origem de um autor são imutáveis');
END;

CREATE TRIGGER tg_autores_sem_exclusao
BEFORE DELETE ON autores
BEGIN
    SELECT RAISE(ABORT, 'autores não podem ser excluídos; desative-os');
END;
