-- Dados da Câmara (documento mestre, §12) e campos opcionais do selo (§4).
-- Cada alteração é um registro novo. A versão da matéria guarda o registro usado no protocolo,
-- para que alterar os dados não mude retroativamente selo e comprovante (§12).

CREATE TABLE dados_institucionais (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    nome          TEXT NOT NULL CHECK (length(nome) > 0),
    departamento  TEXT,
    municipio     TEXT,
    uf            TEXT CHECK (uf IS NULL OR length(uf) = 2),
    cnpj          TEXT,
    texto_livre   TEXT,
    -- campos opcionais mostrados no selo, separados por vírgula (vazio: nenhum)
    campos_selo   TEXT NOT NULL,
    vigente_desde TEXT NOT NULL,
    alterado_por  TEXT REFERENCES usuarios (id),
    CHECK ((municipio IS NULL) = (uf IS NULL))
) STRICT;

CREATE TRIGGER tg_dados_institucionais_imutaveis_upd
BEFORE UPDATE ON dados_institucionais
BEGIN
    SELECT RAISE(ABORT, 'dados institucionais registrados não podem ser alterados');
END;

CREATE TRIGGER tg_dados_institucionais_imutaveis_del
BEFORE DELETE ON dados_institucionais
BEGIN
    SELECT RAISE(ABORT, 'dados institucionais registrados não podem ser apagados');
END;

-- Nulo nas versões anteriores a esta migração e nas protocoladas antes de a Câmara ser configurada.
ALTER TABLE materia_versoes ADD COLUMN dados_institucionais_id INTEGER REFERENCES dados_institucionais (id);
