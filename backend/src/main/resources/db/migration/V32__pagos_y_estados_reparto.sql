-- Modulo de pagos desacoplado de proveedor + estados de retencion/disputa en reparto_cobro_linea.
CREATE TABLE IF NOT EXISTS pago (
    id                 uuid PRIMARY KEY,
    ot_id              uuid           NOT NULL,
    tipo               varchar(20)    NOT NULL,
    pasarela           varchar(40)    NOT NULL,
    referencia_externa varchar(120)   NOT NULL UNIQUE,
    idempotency_key    varchar(128)   NOT NULL UNIQUE,
    monto              numeric(14, 2) NOT NULL,
    moneda             varchar(3)     NOT NULL DEFAULT 'COP',
    estado             varchar(20)    NOT NULL,
    creado_en          timestamptz    NOT NULL,
    confirmado_en      timestamptz,
    version            bigint         NOT NULL DEFAULT 0,
    CONSTRAINT pago_tipo_check
        CHECK (tipo IN ('VISITA', 'SALDO')),
    CONSTRAINT pago_estado_check
        CHECK (estado IN ('PENDIENTE', 'APROBADO', 'RECHAZADO', 'ANULADO', 'REEMBOLSADO'))
);

CREATE INDEX IF NOT EXISTS idx_pago_ot_id ON pago (ot_id);

ALTER TABLE reparto_cobro_linea DROP CONSTRAINT IF EXISTS reparto_cobro_linea_estado_check;
ALTER TABLE reparto_cobro_linea ADD CONSTRAINT reparto_cobro_linea_estado_check
    CHECK (estado IN ('RETENIDO', 'EN_DISPUTA', 'LISTO_PARA_PAGO', 'LIQUIDADO', 'REVERTIDO'));
