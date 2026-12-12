-- Precio total que cobra el proveedor ganador por los repuestos de un
-- requerimiento. Nulable: las asignaciones previas (y las apps que aun no lo
-- envian) no lo traen; el presupuesto exige el precio antes de enviarse.
ALTER TABLE requerimiento_insumo
    ADD COLUMN IF NOT EXISTS precio_total numeric(14, 2);

ALTER TABLE requerimiento_insumo DROP CONSTRAINT IF EXISTS requerimiento_insumo_precio_positivo;
ALTER TABLE requerimiento_insumo ADD CONSTRAINT requerimiento_insumo_precio_positivo
    CHECK (precio_total IS NULL OR precio_total > 0);
