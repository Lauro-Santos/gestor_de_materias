-- Pesquisa de matérias (documento mestre, §11).

-- Índice textual da versão vigente de cada matéria: identificação, tipo, autores e ementa.
-- Sem diferenciar maiúsculas nem acentos ("praca" encontra "praça"). É atualizado na mesma
-- transação que grava a matéria; pode ser refeito a qualquer momento a partir das tabelas.
CREATE VIRTUAL TABLE pesquisa_materias USING fts5(
    materia_id UNINDEXED,
    identificacao,
    tipo,
    autores,
    ementa,
    tokenize = 'unicode61 remove_diacritics 2'
);

INSERT INTO pesquisa_materias (materia_id, identificacao, tipo, autores, ementa)
SELECT m.id,
       IFNULL(v.tipo_sigla || ' ', '') || printf('%03d/%d', v.numero_materia, v.exercicio)
           || ' ' || printf('%03d/%d', v.numero_geral, v.exercicio),
       v.tipo_nome,
       (SELECT group_concat(autor_nome, '; ' ORDER BY ordem) FROM versao_autores
        WHERE materia_id = m.id AND versao = v.versao),
       v.ementa
FROM materias m JOIN materia_versoes v ON v.materia_id = m.id AND v.versao = m.versao_vigente;

-- Filtros frequentes.
CREATE INDEX ix_materia_versoes_tipo ON materia_versoes (tipo_id, exercicio, numero_materia);
CREATE INDEX ix_materia_versoes_data ON materia_versoes (data_oficial);
CREATE INDEX ix_materias_estado ON materias (estado);
