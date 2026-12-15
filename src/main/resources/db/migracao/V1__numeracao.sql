-- Numeração de protocolos (documento mestre, §2 e §14).
-- O escopo geral é representado por tipo_id NULL; os índices usam IFNULL(tipo_id, '')
-- para que a unicidade valha também nesse escopo.

CREATE TABLE sequencias (
    id              INTEGER PRIMARY KEY,
    exercicio       INTEGER NOT NULL CHECK (exercicio BETWEEN 1900 AND 9999),
    tipo_id         TEXT CHECK (tipo_id IS NULL OR length(trim(tipo_id)) > 0),
    maior_atribuido INTEGER NOT NULL DEFAULT 0 CHECK (maior_atribuido >= 0)
) STRICT;

CREATE UNIQUE INDEX ux_sequencias_escopo ON sequencias (exercicio, IFNULL(tipo_id, ''));

CREATE TABLE numeracoes (
    id                  TEXT PRIMARY KEY,
    sequencia_id        INTEGER NOT NULL REFERENCES sequencias (id),
    numero              INTEGER NOT NULL CHECK (numero >= 1),
    materia_id          TEXT NOT NULL CHECK (length(materia_id) > 0),
    origem              TEXT NOT NULL CHECK (origem IN ('AUTOMATICA', 'MANUAL')),
    motivo              TEXT,
    estado              TEXT NOT NULL CHECK (estado IN ('RESERVADA', 'VIGENTE', 'LIBERADA', 'DESCARTADA')),
    reservada_em        TEXT NOT NULL,
    confirmada_em       TEXT,
    encerrada_em        TEXT,
    motivo_encerramento TEXT,
    CHECK (origem = 'AUTOMATICA' OR length(trim(IFNULL(motivo, ''))) > 0),
    CHECK (estado NOT IN ('LIBERADA', 'DESCARTADA') OR (encerrada_em IS NOT NULL AND motivo_encerramento IS NOT NULL))
) STRICT;

-- Nunca dois números vigentes ou reservados iguais no mesmo escopo.
CREATE UNIQUE INDEX ux_numeracoes_numero_ativo
    ON numeracoes (sequencia_id, numero) WHERE estado IN ('RESERVADA', 'VIGENTE');

-- Uma matéria tem no máximo um número vigente e uma reserva pendente por escopo.
CREATE UNIQUE INDEX ux_numeracoes_materia_vigente
    ON numeracoes (sequencia_id, materia_id) WHERE estado = 'VIGENTE';
CREATE UNIQUE INDEX ux_numeracoes_materia_reservada
    ON numeracoes (sequencia_id, materia_id) WHERE estado = 'RESERVADA';

CREATE INDEX ix_numeracoes_materia ON numeracoes (materia_id);

-- Defesa em profundidade: as regras abaixo valem mesmo que um defeito no aplicativo
-- ou uma edição manual do banco tente violá-las.

CREATE TRIGGER tg_sequencias_nao_retrocede
BEFORE UPDATE OF maior_atribuido ON sequencias
WHEN NEW.maior_atribuido < OLD.maior_atribuido
BEGIN
    SELECT RAISE(ABORT, 'o contador de numeração não pode retroceder');
END;

CREATE TRIGGER tg_sequencias_escopo_imutavel
BEFORE UPDATE OF exercicio, tipo_id ON sequencias
BEGIN
    SELECT RAISE(ABORT, 'o escopo de uma sequência é imutável');
END;

CREATE TRIGGER tg_sequencias_sem_exclusao
BEFORE DELETE ON sequencias
BEGIN
    SELECT RAISE(ABORT, 'sequências não podem ser excluídas');
END;

CREATE TRIGGER tg_numeracoes_sem_exclusao
BEFORE DELETE ON numeracoes
BEGIN
    SELECT RAISE(ABORT, 'o histórico de numeração não pode ser excluído');
END;

CREATE TRIGGER tg_numeracoes_vinculo_imutavel
BEFORE UPDATE OF id, sequencia_id, numero, materia_id, origem, motivo, reservada_em ON numeracoes
BEGIN
    SELECT RAISE(ABORT, 'o vínculo histórico de uma numeração é imutável');
END;

CREATE TRIGGER tg_numeracoes_transicao
BEFORE UPDATE OF estado ON numeracoes
WHEN NOT (
       OLD.estado = NEW.estado
    OR (OLD.estado = 'RESERVADA' AND NEW.estado IN ('VIGENTE', 'DESCARTADA'))
    OR (OLD.estado = 'VIGENTE' AND NEW.estado = 'LIBERADA')
)
BEGIN
    SELECT RAISE(ABORT, 'transição de estado de numeração não permitida');
END;

CREATE TRIGGER tg_numeracoes_confirmada_avanca_contador
AFTER UPDATE OF estado ON numeracoes
WHEN NEW.estado = 'VIGENTE'
     AND (SELECT maior_atribuido FROM sequencias WHERE id = NEW.sequencia_id) < NEW.numero
BEGIN
    SELECT RAISE(ABORT, 'número vigente acima do contador da sequência');
END;

CREATE TRIGGER tg_numeracoes_inserida_vigente_dentro_do_contador
BEFORE INSERT ON numeracoes
WHEN NEW.estado = 'VIGENTE'
     AND (SELECT maior_atribuido FROM sequencias WHERE id = NEW.sequencia_id) < NEW.numero
BEGIN
    SELECT RAISE(ABORT, 'número vigente acima do contador da sequência');
END;
