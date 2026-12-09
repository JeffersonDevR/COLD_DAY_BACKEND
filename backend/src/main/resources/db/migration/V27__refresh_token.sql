-- V26 - Refresh tokens de sesion (rotativos, con deteccion de reuso).
-- Solo se guarda el hash (SHA-256) del token. `familia` agrupa la cadena de rotaciones de un
-- login: si un token ya usado se presenta de nuevo, se revoca toda la familia. `token_version`
-- copia usuario.token_version al emitir, de modo que cambiar la contrasena (que lo incrementa)
-- invalida los refresh tokens vivos.
CREATE TABLE refresh_token (
    id            BIGSERIAL PRIMARY KEY,
    usuario_id    BIGINT       NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    token_hash    VARCHAR(64)  NOT NULL,
    familia       VARCHAR(36)  NOT NULL,
    token_version INTEGER      NOT NULL,
    creado_en     TIMESTAMPTZ  NOT NULL,
    expira_en     TIMESTAMPTZ  NOT NULL,
    usado_en      TIMESTAMPTZ,
    revocado      BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX idx_refresh_token_usuario ON refresh_token (usuario_id);
CREATE INDEX idx_refresh_token_familia ON refresh_token (familia);
CREATE INDEX idx_refresh_token_expira ON refresh_token (expira_en);
