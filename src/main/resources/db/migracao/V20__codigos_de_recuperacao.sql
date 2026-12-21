-- Códigos de recuperação de acesso (documento mestre, §7; APROVADO em 2026-12-21): um do suporte e
-- um da Câmara. Só o resumo Argon2id do código fica guardado; resumo nulo = nunca gerado ou já usado.
CREATE TABLE codigos_de_recuperacao (
    tipo               TEXT PRIMARY KEY CHECK (tipo IN ('SUPORTE', 'CAMARA')),
    resumo             TEXT,
    gerado_em          TEXT,
    gerado_por         TEXT REFERENCES usuarios (id),
    tentativas_erradas INTEGER NOT NULL DEFAULT 0 CHECK (tentativas_erradas >= 0),
    bloqueado_ate      TEXT
) STRICT;
