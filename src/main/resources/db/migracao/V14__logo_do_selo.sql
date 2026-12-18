-- Logo da Câmara no selo (§4, RF069–076): o SVG conferido, a cor da recoloração, o lado e o
-- tamanho. Fica no registro dos dados da Câmara, que nunca muda depois de gravado: as matérias
-- já protocoladas mantêm a logo da época, mesmo quando corrigidas.

ALTER TABLE dados_institucionais ADD COLUMN logo_svg TEXT;
ALTER TABLE dados_institucionais ADD COLUMN logo_cor TEXT CHECK (logo_cor IS NULL OR logo_cor IN ('CINZA_CLARO', 'COR_DO_SELO'));
ALTER TABLE dados_institucionais ADD COLUMN logo_lado TEXT CHECK (logo_lado IS NULL OR logo_lado IN ('ESQUERDA', 'DIREITA'));
ALTER TABLE dados_institucionais ADD COLUMN logo_tamanho INTEGER CHECK (logo_tamanho IS NULL OR logo_tamanho BETWEEN 50 AND 100);

-- Os quatro campos da logo vêm juntos, ou nenhum (ADD COLUMN não aceita CHECK entre colunas).
CREATE TRIGGER tg_dados_institucionais_logo_completa
BEFORE INSERT ON dados_institucionais
WHEN NOT ((NEW.logo_svg IS NULL AND NEW.logo_cor IS NULL AND NEW.logo_lado IS NULL AND NEW.logo_tamanho IS NULL)
       OR (NEW.logo_svg IS NOT NULL AND NEW.logo_cor IS NOT NULL AND NEW.logo_lado IS NOT NULL AND NEW.logo_tamanho IS NOT NULL))
BEGIN
    SELECT RAISE(ABORT, 'logo do selo incompleta');
END;
