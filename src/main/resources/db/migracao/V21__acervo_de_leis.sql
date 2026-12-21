-- Acervo local de leis (documento mestre, §9). Decisão do usuário (2026-12-21): por enquanto as
-- leis são colocadas manualmente, uma a uma ou por planilha, com PDF opcional; ao protocolar um
-- Projeto de Lei, as leis semelhantes aparecem num alerta separado.

CREATE TABLE leis (
    id               TEXT PRIMARY KEY,
    jurisdicao       TEXT NOT NULL CHECK (length(trim(jurisdicao)) > 0),
    jurisdicao_chave TEXT NOT NULL CHECK (length(jurisdicao_chave) > 0),
    tipo             TEXT NOT NULL CHECK (tipo IN ('LEI_ORGANICA', 'EMENDA_A_LEI_ORGANICA', 'LEI_COMPLEMENTAR',
                         'LEI_ORDINARIA', 'DECRETO_LEGISLATIVO', 'RESOLUCAO', 'DECRETO')),
    numero           INTEGER NOT NULL CHECK (numero > 0),
    ano              INTEGER NOT NULL CHECK (ano BETWEEN 1800 AND 2999),
    ementa           TEXT NOT NULL CHECK (length(trim(ementa)) > 0),
    publicacao       TEXT CHECK (publicacao IS NULL OR publicacao GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'),
    situacao         TEXT NOT NULL CHECK (situacao IN ('VIGENTE', 'REVOGADA', 'PARCIALMENTE_REVOGADA', 'DESCONHECIDA')),
    nota_situacao    TEXT,
    link             TEXT,
    documento        TEXT REFERENCES documentos (hash),
    nome_arquivo     TEXT,
    fonte            TEXT NOT NULL CHECK (length(trim(fonte)) > 0),
    cadastrada_por   TEXT NOT NULL REFERENCES usuarios (id),
    cadastrada_em    TEXT NOT NULL,
    alterada_em      TEXT NOT NULL,
    UNIQUE (jurisdicao_chave, tipo, numero, ano),
    CHECK ((documento IS NULL) = (nome_arquivo IS NULL))
) STRICT;

-- Um mesmo PDF não pode ser o texto de duas leis.
CREATE UNIQUE INDEX ux_leis_documento ON leis (documento) WHERE documento IS NOT NULL;
CREATE INDEX ix_leis_ano ON leis (ano DESC, numero DESC);

-- Palavras da identificação e da ementa, como o índice das matérias.
CREATE VIRTUAL TABLE pesquisa_leis USING fts5(
    lei UNINDEXED,
    identificacao,
    ementa,
    tokenize = 'unicode61 remove_diacritics 2'
);

-- Tipos de matéria cuja ementa é comparada com as leis do acervo (§8, exceção dos Projetos de
-- Lei). REFERÊNCIA: ligado nos tipos cujo nome começa por "Projeto de Lei"; o gestor muda.
ALTER TABLE tipos_materia ADD COLUMN compara_com_leis INTEGER NOT NULL DEFAULT 0 CHECK (compara_com_leis IN (0, 1));
UPDATE tipos_materia SET compara_com_leis = 1 WHERE lower(nome) LIKE 'projeto de lei%';
