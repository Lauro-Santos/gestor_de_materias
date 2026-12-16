-- Bloqueio temporário após senhas erradas seguidas (§7, REFERÊNCIA: 5 tentativas, 15 minutos).
ALTER TABLE usuarios ADD COLUMN tentativas_erradas INTEGER NOT NULL DEFAULT 0 CHECK (tentativas_erradas >= 0);
ALTER TABLE usuarios ADD COLUMN bloqueado_ate TEXT;
