-- Selo e comprovante (documento mestre, §4, §5, §6 e §8).

-- PDF protocolado de cada versão: o original com selo, ou o comprovante separado quando o PDF é
-- assinado ou protegido (APROVADO em 2026-12-16). O selo guarda a configuração histórica.
ALTER TABLE materia_versoes ADD COLUMN documento_protocolado TEXT REFERENCES documentos (hash);
ALTER TABLE materia_versoes ADD COLUMN forma_entrega TEXT;
ALTER TABLE materia_versoes ADD COLUMN selo TEXT;

CREATE TRIGGER tg_materia_versoes_entrega_coerente
BEFORE INSERT ON materia_versoes
WHEN (NEW.documento_original IS NULL) <> (NEW.documento_protocolado IS NULL)
  OR (NEW.documento_protocolado IS NULL) <> (NEW.forma_entrega IS NULL)
  OR (NEW.forma_entrega IS NOT NULL AND NEW.forma_entrega NOT IN ('SELO', 'COMPROVANTE'))
  OR ((NEW.forma_entrega IS 'SELO') <> (NEW.selo IS NOT NULL))
BEGIN
    SELECT RAISE(ABORT, 'PDF protocolado, forma de entrega e selo incoerentes');
END;

-- Configuração do selo no rascunho (o padrão é o modelo Institucional no topo à direita).
ALTER TABLE rascunhos ADD COLUMN selo TEXT NOT NULL DEFAULT 'INSTITUCIONAL|3:0:100|';

-- Duplicidade (§8): passam a contar o PDF original e o PDF protocolado de cada matéria vigente.
-- A tabela é refeita porque cada matéria agora tem até dois PDFs vigentes.
DROP TRIGGER tg_documento_vigente_nova_versao;
DROP TRIGGER tg_documento_vigente_cancelamento;

CREATE TABLE documentos_vigentes_novo (
    documento  TEXT PRIMARY KEY REFERENCES documentos (hash),
    materia_id TEXT NOT NULL REFERENCES materias (id)
) STRICT;
INSERT INTO documentos_vigentes_novo (documento, materia_id) SELECT documento, materia_id FROM documentos_vigentes;
DROP TABLE documentos_vigentes;
ALTER TABLE documentos_vigentes_novo RENAME TO documentos_vigentes;
CREATE INDEX ix_documentos_vigentes_materia ON documentos_vigentes (materia_id);

CREATE TRIGGER tg_documento_vigente_nova_versao
AFTER INSERT ON materia_versoes
WHEN NEW.versao = (SELECT versao_vigente FROM materias WHERE id = NEW.materia_id)
 AND (SELECT estado FROM materias WHERE id = NEW.materia_id) = 'PROTOCOLADA'
BEGIN
    DELETE FROM documentos_vigentes WHERE materia_id = NEW.materia_id;
    INSERT INTO documentos_vigentes (documento, materia_id)
        SELECT NEW.documento_original, NEW.materia_id WHERE NEW.documento_original IS NOT NULL;
    INSERT INTO documentos_vigentes (documento, materia_id)
        SELECT NEW.documento_protocolado, NEW.materia_id
        WHERE NEW.documento_protocolado IS NOT NULL AND NEW.documento_protocolado <> NEW.documento_original;
END;

CREATE TRIGGER tg_documento_vigente_cancelamento
AFTER UPDATE OF estado ON materias
WHEN NEW.estado = 'CANCELADA'
BEGIN
    DELETE FROM documentos_vigentes WHERE materia_id = NEW.id;
END;
