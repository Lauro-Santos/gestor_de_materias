-- Decisões do usuário de 2026-12-21 (§4, §3, §19).

-- Selo padrão por tipo de matéria: modelo, posição e escala com que o rascunho começa, no mesmo
-- código usado pelo rascunho (sem ajustes por página). Nulo: o padrão geral.
ALTER TABLE tipos_materia ADD COLUMN selo_padrao TEXT CHECK (selo_padrao IS NULL OR length(selo_padrao) > 0);

-- Exclusão de tipos e autores nunca usados. Usado uma vez (rascunho, mesmo descartado, versão de
-- matéria, numeração, ou autor copiado para outro exercício), o cadastro só pode ser desativado.
DROP TRIGGER tg_tipos_materia_sem_exclusao;

CREATE TRIGGER tg_tipos_materia_exclusao_so_sem_uso
BEFORE DELETE ON tipos_materia
WHEN EXISTS (SELECT 1 FROM materia_versoes WHERE tipo_id = OLD.id)
  OR EXISTS (SELECT 1 FROM rascunhos WHERE tipo_id = OLD.id)
  OR EXISTS (SELECT 1 FROM sequencias WHERE tipo_id = OLD.id)
BEGIN
    SELECT RAISE(ABORT, 'tipo de matéria já usado não pode ser excluído; desative-o');
END;

DROP TRIGGER tg_autores_sem_exclusao;

CREATE TRIGGER tg_autores_exclusao_so_sem_uso
BEFORE DELETE ON autores
WHEN EXISTS (SELECT 1 FROM versao_autores WHERE autor_id = OLD.id)
  OR EXISTS (SELECT 1 FROM rascunho_autores WHERE autor_id = OLD.id)
  OR EXISTS (SELECT 1 FROM autores WHERE copiado_de = OLD.id)
BEGIN
    SELECT RAISE(ABORT, 'autor já usado não pode ser excluído; desative-o');
END;
