-- Reparto del cobro de cada orden: la plataforma retiene el total que paga el
-- cliente y registra lo que corresponde a cada parte (tecnico, proveedor y su
-- propia comision). RETENIDO hasta que se liquide a cada beneficiario.
-- ot_id y beneficiario_id son UUID escalares sin FK: el registro contable no
-- debe impedir limpiar ni archivar ordenes, y el beneficiario puede ser
-- tecnico o proveedor (dos tablas distintas).
CREATE TABLE IF NOT EXISTS reparto_cobro_linea (
    id                  uuid PRIMARY KEY,
    ot_id               uuid           NOT NULL,
    beneficiario        varchar(20)    NOT NULL,
    beneficiario_id     uuid,
    concepto            varchar(30)    NOT NULL,
    bruto               numeric(14, 2) NOT NULL,
    porcentaje_comision numeric(5, 4)  NOT NULL,
    comision            numeric(14, 2) NOT NULL,
    neto                numeric(14, 2) NOT NULL,
    estado              varchar(20)    NOT NULL,
    creada_en           timestamptz    NOT NULL,
    CONSTRAINT reparto_cobro_linea_beneficiario_check
        CHECK (beneficiario IN ('TECNICO', 'PROVEEDOR', 'PLATAFORMA')),
    CONSTRAINT reparto_cobro_linea_concepto_check
        CHECK (concepto IN ('MANO_DE_OBRA', 'REPUESTOS_PROPIOS', 'REPUESTOS_PROVEEDOR', 'COMISION')),
    CONSTRAINT reparto_cobro_linea_estado_check
        CHECK (estado IN ('RETENIDO', 'LIQUIDADO'))
);

CREATE INDEX IF NOT EXISTS idx_reparto_linea_ot_id ON reparto_cobro_linea (ot_id);
CREATE INDEX IF NOT EXISTS idx_reparto_linea_beneficiario ON reparto_cobro_linea (beneficiario_id);
