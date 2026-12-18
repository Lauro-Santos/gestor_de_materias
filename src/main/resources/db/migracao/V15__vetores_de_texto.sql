-- Vetores das ementas calculados por um modelo de IA de contexto rodando no computador (§8,
-- similaridade semântica). Dados derivados: apagar só obriga a recalcular. Separados por modelo,
-- para nunca misturar vetores de modelos diferentes. Vazia enquanto não houver modelo instalado.

CREATE TABLE vetores_de_texto (
    modelo      TEXT NOT NULL CHECK (length(modelo) > 0),
    hash_texto  TEXT NOT NULL CHECK (length(hash_texto) = 64),
    dimensao    INTEGER NOT NULL CHECK (dimensao > 0),
    -- floats de 32 bits, little-endian
    vetor       BLOB NOT NULL CHECK (length(vetor) = 4 * dimensao),
    criado_em   TEXT NOT NULL,
    PRIMARY KEY (modelo, hash_texto)
) STRICT;
