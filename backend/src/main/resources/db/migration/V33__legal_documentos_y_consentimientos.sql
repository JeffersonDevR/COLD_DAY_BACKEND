CREATE TABLE IF NOT EXISTS documento_legal (
    id UUID PRIMARY KEY,
    tipo VARCHAR(64) NOT NULL,
    version VARCHAR(32) NOT NULL,
    titulo VARCHAR(255) NOT NULL,
    url_publica TEXT NOT NULL,
    contenido_hash_sha256 VARCHAR(64) NOT NULL,
    obligatorio BOOLEAN NOT NULL,
    vigente_desde TIMESTAMPTZ NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_documento_legal_activo_tipo
    ON documento_legal (activo, tipo);

CREATE TABLE IF NOT EXISTS consentimiento_usuario (
    id UUID PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuario(id),
    rol VARCHAR(32) NOT NULL,
    documento_legal_id UUID NOT NULL REFERENCES documento_legal(id),
    tipo_documento VARCHAR(64) NOT NULL,
    version_aceptada VARCHAR(32) NOT NULL,
    aceptado BOOLEAN NOT NULL,
    fecha_hora_utc TIMESTAMPTZ NOT NULL,
    ip_origen VARCHAR(64),
    user_agent TEXT,
    dispositivo_id VARCHAR(128)
);

CREATE INDEX IF NOT EXISTS idx_consentimiento_usuario_doc
    ON consentimiento_usuario (usuario_id, documento_legal_id, fecha_hora_utc DESC);

CREATE INDEX IF NOT EXISTS idx_consentimiento_usuario_tipo
    ON consentimiento_usuario (usuario_id, tipo_documento, fecha_hora_utc DESC);
