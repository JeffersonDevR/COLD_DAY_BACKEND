ALTER TABLE usuario
    ADD COLUMN IF NOT EXISTS fecha_eliminacion_utc TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_usuario_eliminacion
    ON usuario (fecha_eliminacion_utc)
    WHERE fecha_eliminacion_utc IS NOT NULL;
