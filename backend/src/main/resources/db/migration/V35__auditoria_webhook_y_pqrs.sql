ALTER TABLE pago
    ADD COLUMN IF NOT EXISTS webhook_payload_crudo TEXT,
    ADD COLUMN IF NOT EXISTS webhook_headers_firma TEXT,
    ADD COLUMN IF NOT EXISTS webhook_referencia_pasarela VARCHAR(120),
    ADD COLUMN IF NOT EXISTS webhook_fecha_recepcion_utc TIMESTAMPTZ;

CREATE SEQUENCE IF NOT EXISTS pqrs_radicado_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS solicitud_pqrs (
    id UUID PRIMARY KEY,
    numero_radicado VARCHAR(32) NOT NULL UNIQUE,
    usuario_id BIGINT REFERENCES usuario(id),
    ot_id UUID REFERENCES ot(id),
    tipo VARCHAR(20) NOT NULL,
    descripcion TEXT NOT NULL,
    estado VARCHAR(20) NOT NULL,
    fecha_creacion_utc TIMESTAMPTZ NOT NULL,
    fecha_limite_respuesta_utc TIMESTAMPTZ NOT NULL,
    CONSTRAINT solicitud_pqrs_tipo_check
        CHECK (tipo IN ('PETICION', 'QUEJA', 'RECLAMO', 'SUGERENCIA')),
    CONSTRAINT solicitud_pqrs_estado_check
        CHECK (estado IN ('ABIERTA', 'EN_TRAMITE', 'RESUELTA'))
);

CREATE INDEX IF NOT EXISTS idx_solicitud_pqrs_usuario_id ON solicitud_pqrs (usuario_id);
CREATE INDEX IF NOT EXISTS idx_solicitud_pqrs_estado ON solicitud_pqrs (estado);
