-- OCR de PDFs digitalizados (documento mestre, §3 e §11). Feito no próprio computador (Tesseract).
-- paginas_ocr: páginas cujo texto veio do OCR; confianca_ocr: média informada pelo OCR (0 a 100);
-- versao_ocr: versão do OCR já tentado (nula: ainda não tentado). Quando o OCR mudar, os PDFs
-- tentados por versão anterior voltam a aguardar.
ALTER TABLE textos_documentos ADD COLUMN paginas_ocr INTEGER NOT NULL DEFAULT 0 CHECK (paginas_ocr >= 0);
ALTER TABLE textos_documentos ADD COLUMN confianca_ocr INTEGER CHECK (confianca_ocr BETWEEN 0 AND 100);
ALTER TABLE textos_documentos ADD COLUMN versao_ocr INTEGER CHECK (versao_ocr > 0);
