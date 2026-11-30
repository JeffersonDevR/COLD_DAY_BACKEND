-- Archivos en el bucket privado: solo se guarda la clave del objeto, su tipo y la fecha de carga.
-- Todas las columnas son opcionales: las filas anteriores y las apps antiguas siguen funcionando sin archivo.
ALTER TABLE documento_tecnico  ADD COLUMN IF NOT EXISTS archivo_clave VARCHAR(300);
ALTER TABLE documento_tecnico  ADD COLUMN IF NOT EXISTS archivo_tipo VARCHAR(50);
ALTER TABLE documento_tecnico  ADD COLUMN IF NOT EXISTS archivo_cargado_en TIMESTAMPTZ;

ALTER TABLE documento_proveedor ADD COLUMN IF NOT EXISTS archivo_clave VARCHAR(300);
ALTER TABLE documento_proveedor ADD COLUMN IF NOT EXISTS archivo_tipo VARCHAR(50);
ALTER TABLE documento_proveedor ADD COLUMN IF NOT EXISTS archivo_cargado_en TIMESTAMPTZ;

ALTER TABLE liquidacion ADD COLUMN IF NOT EXISTS archivo_clave VARCHAR(300);
ALTER TABLE liquidacion ADD COLUMN IF NOT EXISTS archivo_tipo VARCHAR(50);
ALTER TABLE liquidacion ADD COLUMN IF NOT EXISTS archivo_cargado_en TIMESTAMPTZ;
