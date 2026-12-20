-- Conferência do relógio antes dos atos oficiais (§2): maior data da auditoria, e filtros por
-- período no relatório de auditoria (§11).
CREATE INDEX ix_auditoria_ocorrido_em ON auditoria (ocorrido_em);
