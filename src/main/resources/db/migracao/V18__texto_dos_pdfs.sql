-- Texto dos PDFs para a pesquisa documental (documento mestre, §11).

-- Situação da leitura do texto de cada PDF guardado. O texto é lido no computador, sem enviar o
-- PDF a lugar nenhum. PDF digitalizado (imagem) fica SEM_TEXTO até existir OCR (§3, futuro).
-- "versao" é a versão do leitor: quando o leitor melhorar, os PDFs lidos por versão anterior
-- são lidos de novo.
CREATE TABLE textos_documentos (
    documento         TEXT PRIMARY KEY REFERENCES documentos (hash),
    situacao          TEXT NOT NULL CHECK (situacao IN ('COM_TEXTO', 'PARCIAL', 'SEM_TEXTO', 'FALHOU')),
    paginas           INTEGER NOT NULL CHECK (paginas > 0),
    paginas_com_texto INTEGER NOT NULL CHECK (paginas_com_texto BETWEEN 0 AND paginas),
    caracteres        INTEGER NOT NULL CHECK (caracteres >= 0),
    truncado          INTEGER NOT NULL CHECK (truncado IN (0, 1)),
    detalhe           TEXT,
    versao            INTEGER NOT NULL CHECK (versao > 0),
    lido_em           TEXT NOT NULL
) STRICT;

-- Índice textual, um registro por PDF. Sem diferenciar maiúsculas nem acentos, como o das ementas.
CREATE VIRTUAL TABLE pesquisa_textos USING fts5(
    documento UNINDEXED,
    texto,
    tokenize = 'unicode61 remove_diacritics 2'
);
