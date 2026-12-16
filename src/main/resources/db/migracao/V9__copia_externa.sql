-- Cópia externa na pasta de fácil acesso (documento mestre, §5).
-- O estado da cópia é separado do estado oficial da matéria: uma falha ao gravar na pasta
-- externa não desfaz o protocolo; a matéria fica pendente e a cópia é repetida.

CREATE TABLE configuracoes (
    chave       TEXT PRIMARY KEY,
    valor       TEXT NOT NULL,
    alterada_em TEXT NOT NULL
) STRICT;

CREATE TABLE copias_externas (
    materia_id    TEXT PRIMARY KEY REFERENCES materias (id),
    estado        TEXT NOT NULL CHECK (estado IN ('PENDENTE', 'EM_DIA', 'CONFLITO')),
    detalhe       TEXT,
    atualizada_em TEXT NOT NULL,
    -- quando ficou pendente pela última vez: ordem de repetição
    marcada_em    TEXT NOT NULL
) STRICT;

CREATE INDEX copias_externas_estado ON copias_externas (estado, marcada_em);

-- Arquivos que o sistema gravou na pasta externa. Só estes, e com o mesmo conteúdo, podem ser
-- substituídos ou apagados pelo sistema. Caminho relativo à pasta, sem distinguir maiúsculas
-- (Windows).
CREATE TABLE arquivos_externos (
    caminho    TEXT PRIMARY KEY COLLATE NOCASE,
    materia_id TEXT NOT NULL REFERENCES materias (id),
    sha256     TEXT NOT NULL CHECK (length(sha256) = 64),
    gravado_em TEXT NOT NULL
) STRICT;

CREATE INDEX arquivos_externos_materia ON arquivos_externos (materia_id);
