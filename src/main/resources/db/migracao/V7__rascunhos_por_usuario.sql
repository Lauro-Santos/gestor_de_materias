-- Rascunhos são privados de quem os criou (APROVADO pelo usuário em 2026-12-16).
-- Cada usuário tem no máximo um rascunho aberto por PDF; usuários diferentes podem preparar o
-- mesmo PDF sem saber um do outro, e a duplicidade é barrada no protocolo (§8).
DROP INDEX ux_rascunhos_aberto_por_documento;

CREATE UNIQUE INDEX ux_rascunhos_aberto_por_usuario_e_documento
    ON rascunhos (criado_por, documento) WHERE estado = 'ABERTO';
