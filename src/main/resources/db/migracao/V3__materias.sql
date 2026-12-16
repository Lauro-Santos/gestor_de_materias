-- Matérias protocoladas e suas versões (documento mestre, §6 e §14).
-- Versões são imutáveis; a matéria aponta para a versão vigente. Nada é excluído.

CREATE TABLE materias (
    id                  TEXT PRIMARY KEY,
    estado              TEXT NOT NULL CHECK (estado IN ('PROTOCOLADA', 'CANCELADA')),
    versao_vigente      INTEGER NOT NULL CHECK (versao_vigente >= 1),
    criada_em           TEXT NOT NULL,
    cancelada_em        TEXT,
    motivo_cancelamento TEXT,
    CHECK ((estado = 'CANCELADA') = (cancelada_em IS NOT NULL AND length(trim(IFNULL(motivo_cancelamento, ''))) > 0)),
    -- A versão vigente precisa existir; verificado no fim da transação, pois matéria e versão
    -- são gravadas juntas.
    FOREIGN KEY (id, versao_vigente) REFERENCES materia_versoes (materia_id, versao) DEFERRABLE INITIALLY DEFERRED
) STRICT;

CREATE TABLE materia_versoes (
    materia_id            TEXT NOT NULL REFERENCES materias (id) DEFERRABLE INITIALLY DEFERRED,
    versao                INTEGER NOT NULL CHECK (versao >= 1),
    exercicio             INTEGER NOT NULL CHECK (exercicio BETWEEN 1900 AND 9999),
    tipo_id               TEXT NOT NULL REFERENCES tipos_materia (id),
    tipo_nome             TEXT NOT NULL,
    tipo_sigla            TEXT,
    numero_geral          INTEGER NOT NULL CHECK (numero_geral >= 1),
    atribuicao_geral_id   TEXT NOT NULL REFERENCES numeracoes (id),
    numero_materia        INTEGER NOT NULL CHECK (numero_materia >= 1),
    atribuicao_materia_id TEXT NOT NULL REFERENCES numeracoes (id),
    ementa                TEXT NOT NULL CHECK (length(trim(ementa)) > 0),
    data_oficial          TEXT NOT NULL,
    campos_alterados      TEXT,
    motivo                TEXT,
    criada_em             TEXT NOT NULL,
    PRIMARY KEY (materia_id, versao),
    CHECK ((versao = 1) = (motivo IS NULL AND campos_alterados IS NULL)),
    CHECK (versao = 1 OR length(trim(motivo)) > 0)
) STRICT;

CREATE INDEX ix_materia_versoes_exercicio ON materia_versoes (exercicio, numero_geral);

CREATE TABLE versao_autores (
    materia_id TEXT NOT NULL,
    versao     INTEGER NOT NULL,
    ordem      INTEGER NOT NULL CHECK (ordem >= 1),
    autor_id   TEXT NOT NULL REFERENCES autores (id),
    autor_nome TEXT NOT NULL,
    PRIMARY KEY (materia_id, versao, ordem),
    UNIQUE (materia_id, versao, autor_id),
    FOREIGN KEY (materia_id, versao) REFERENCES materia_versoes (materia_id, versao)
) STRICT;

CREATE INDEX ix_versao_autores_autor ON versao_autores (autor_id);

-- Os números de uma versão nova devem ser atribuições vigentes desta matéria nos escopos certos.
CREATE TRIGGER tg_materia_versoes_numeros_coerentes
BEFORE INSERT ON materia_versoes
WHEN NOT EXISTS (
        SELECT 1 FROM numeracoes n JOIN sequencias s ON s.id = n.sequencia_id
        WHERE n.id = NEW.atribuicao_geral_id AND n.materia_id = NEW.materia_id
          AND n.numero = NEW.numero_geral AND n.estado = 'VIGENTE'
          AND s.exercicio = NEW.exercicio AND s.tipo_id IS NULL)
  OR NOT EXISTS (
        SELECT 1 FROM numeracoes n JOIN sequencias s ON s.id = n.sequencia_id
        WHERE n.id = NEW.atribuicao_materia_id AND n.materia_id = NEW.materia_id
          AND n.numero = NEW.numero_materia AND n.estado = 'VIGENTE'
          AND s.exercicio = NEW.exercicio AND s.tipo_id = NEW.tipo_id)
BEGIN
    SELECT RAISE(ABORT, 'números da versão não correspondem às atribuições da matéria');
END;

-- Autores da versão devem ser do mesmo exercício.
CREATE TRIGGER tg_versao_autores_exercicio
BEFORE INSERT ON versao_autores
WHEN (SELECT exercicio FROM autores WHERE id = NEW.autor_id)
     <> (SELECT exercicio FROM materia_versoes WHERE materia_id = NEW.materia_id AND versao = NEW.versao)
BEGIN
    SELECT RAISE(ABORT, 'autor de outro exercício');
END;

-- Versões e seus autores são imutáveis e não podem ser excluídos.
CREATE TRIGGER tg_materia_versoes_imutaveis
BEFORE UPDATE ON materia_versoes
BEGIN
    SELECT RAISE(ABORT, 'versões de matéria são imutáveis');
END;

CREATE TRIGGER tg_materia_versoes_sem_exclusao
BEFORE DELETE ON materia_versoes
BEGIN
    SELECT RAISE(ABORT, 'versões de matéria não podem ser excluídas');
END;

CREATE TRIGGER tg_versao_autores_imutaveis
BEFORE UPDATE ON versao_autores
BEGIN
    SELECT RAISE(ABORT, 'autores de uma versão são imutáveis');
END;

CREATE TRIGGER tg_versao_autores_sem_exclusao
BEFORE DELETE ON versao_autores
BEGIN
    SELECT RAISE(ABORT, 'autores de uma versão não podem ser excluídos');
END;

-- Matéria: sem exclusão; cancelamento é terminal; a versão vigente só avança, uma de cada vez.
CREATE TRIGGER tg_materias_sem_exclusao
BEFORE DELETE ON materias
BEGIN
    SELECT RAISE(ABORT, 'matérias não podem ser excluídas; cancele-as');
END;

CREATE TRIGGER tg_materias_cancelamento_terminal
BEFORE UPDATE ON materias
WHEN OLD.estado = 'CANCELADA'
BEGIN
    SELECT RAISE(ABORT, 'matéria cancelada não pode ser alterada nem reativada');
END;

CREATE TRIGGER tg_materias_criacao_imutavel
BEFORE UPDATE OF id, criada_em ON materias
BEGIN
    SELECT RAISE(ABORT, 'identificador e data de criação da matéria são imutáveis');
END;

CREATE TRIGGER tg_materias_versao_avanca
BEFORE UPDATE OF versao_vigente ON materias
WHEN NEW.versao_vigente NOT IN (OLD.versao_vigente, OLD.versao_vigente + 1)
BEGIN
    SELECT RAISE(ABORT, 'a versão vigente só pode avançar para a seguinte');
END;
