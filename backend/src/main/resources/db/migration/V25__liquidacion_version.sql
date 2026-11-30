-- Bloqueo optimista en liquidacion: evita que dos escrituras concurrentes (archivo y referencia del
-- comprobante, o aprobar/rechazar) se pisen en silencio. Las filas existentes arrancan en 0.
ALTER TABLE liquidacion ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
