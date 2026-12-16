-- PDFs guardados, rascunhos e o PDF original de cada versão de matéria (documento mestre, §5, §6, §8 e §14).

-- Um registro por conteúdo (SHA-256). O arquivo fica em <pasta de dados>/documentos/.
CREATE TABLE documentos (
    hash        TEXT PRIMARY KEY CHECK (length(hash) = 64 AND hash NOT GLOB '*[^0-9a-f]*'),
    tamanho     INTEGER NOT NULL CHECK (tamanho > 0),
    paginas     INTEGER NOT NULL CHECK (paginas > 0),
    assinaturas INTEGER NOT NULL CHECK (assinaturas >= 0),
    docmdp      INTEGER CHECK (docmdp IN (1, 2, 3)),
    protegido   INTEGER NOT NULL CHECK (protegido IN (0, 1)),
    recebido_em TEXT NOT NULL
) STRICT;

CREATE TRIGGER tg_documentos_imutaveis
BEFORE UPDATE ON documentos
BEGIN
    SELECT RAISE(ABORT, 'documentos guardados são imutáveis');
END;

CREATE TRIGGER tg_documentos_sem_exclusao
BEFORE DELETE ON documentos
BEGIN
    SELECT RAISE(ABORT, 'documentos guardados não podem ser excluídos');
END;

-- PDF original de cada versão. Nulo apenas nas matérias protocoladas antes deste módulo.
ALTER TABLE materia_versoes ADD COLUMN documento_original TEXT REFERENCES documentos (hash);
ALTER TABLE materia_versoes ADD COLUMN nome_arquivo_original TEXT;

CREATE TRIGGER tg_materia_versoes_pdf_coerente
BEFORE INSERT ON materia_versoes
WHEN (NEW.documento_original IS NULL) <> (NEW.nome_arquivo_original IS NULL)
  OR (NEW.documento_original IS NULL AND NEW.versao > 1 AND EXISTS (
        SELECT 1 FROM materia_versoes v
        WHERE v.materia_id = NEW.materia_id AND v.versao = NEW.versao - 1 AND v.documento_original IS NOT NULL))
BEGIN
    SELECT RAISE(ABORT, 'PDF original incoerente: sem nome, ou removido numa correção');
END;

-- Duplicidade (§8): um mesmo PDF só pode ser o original de uma matéria vigente. Matéria
-- cancelada sai da tabela, e o PDF pode ser importado de novo. Mantida pelos gatilhos abaixo.
CREATE TABLE documentos_vigentes (
    documento  TEXT PRIMARY KEY REFERENCES documentos (hash),
    materia_id TEXT NOT NULL UNIQUE REFERENCES materias (id)
) STRICT;

CREATE TRIGGER tg_documento_vigente_nova_versao
AFTER INSERT ON materia_versoes
WHEN NEW.versao = (SELECT versao_vigente FROM materias WHERE id = NEW.materia_id)
 AND (SELECT estado FROM materias WHERE id = NEW.materia_id) = 'PROTOCOLADA'
BEGIN
    DELETE FROM documentos_vigentes WHERE materia_id = NEW.materia_id;
    INSERT INTO documentos_vigentes (documento, materia_id)
        SELECT NEW.documento_original, NEW.materia_id WHERE NEW.documento_original IS NOT NULL;
END;

CREATE TRIGGER tg_documento_vigente_cancelamento
AFTER UPDATE OF estado ON materias
WHEN NEW.estado = 'CANCELADA'
BEGIN
    DELETE FROM documentos_vigentes WHERE materia_id = NEW.id;
END;

-- Rascunhos (§6): não consomem número. Descartados e protocolados ficam no histórico.
CREATE TABLE rascunhos (
    id           TEXT PRIMARY KEY,
    documento    TEXT NOT NULL REFERENCES documentos (hash),
    nome_arquivo TEXT NOT NULL CHECK (length(nome_arquivo) BETWEEN 1 AND 255),
    tipo_id      TEXT REFERENCES tipos_materia (id),
    ementa       TEXT CHECK (ementa IS NULL OR length(trim(ementa)) > 0),
    estado       TEXT NOT NULL CHECK (estado IN ('ABERTO', 'DESCARTADO', 'PROTOCOLADO')),
    materia_id   TEXT REFERENCES materias (id),
    criado_por   TEXT NOT NULL REFERENCES usuarios (id),
    criado_em    TEXT NOT NULL,
    alterado_em  TEXT NOT NULL,
    CHECK ((estado = 'PROTOCOLADO') = (materia_id IS NOT NULL))
) STRICT;

-- No máximo um rascunho aberto por PDF: importar de novo retoma o existente.
CREATE UNIQUE INDEX ux_rascunhos_aberto_por_documento ON rascunhos (documento) WHERE estado = 'ABERTO';

CREATE TRIGGER tg_rascunhos_encerramento_terminal
BEFORE UPDATE ON rascunhos
WHEN OLD.estado <> 'ABERTO'
BEGIN
    SELECT RAISE(ABORT, 'rascunho descartado ou protocolado não pode ser alterado');
END;

CREATE TRIGGER tg_rascunhos_origem_imutavel
BEFORE UPDATE OF id, documento, nome_arquivo, criado_por, criado_em ON rascunhos
BEGIN
    SELECT RAISE(ABORT, 'PDF, autor e criação do rascunho são imutáveis');
END;

CREATE TRIGGER tg_rascunhos_sem_exclusao
BEFORE DELETE ON rascunhos
BEGIN
    SELECT RAISE(ABORT, 'rascunhos não são excluídos; descarte-os');
END;

CREATE TABLE rascunho_autores (
    rascunho_id TEXT NOT NULL REFERENCES rascunhos (id),
    ordem       INTEGER NOT NULL CHECK (ordem >= 1),
    autor_id    TEXT NOT NULL REFERENCES autores (id),
    PRIMARY KEY (rascunho_id, ordem),
    UNIQUE (rascunho_id, autor_id)
) STRICT;
