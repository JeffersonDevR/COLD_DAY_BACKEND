-- V27: cierra la deuda de V2/V7/V9 (FKs NOT VALID) y añade CHECKs de forma a las
-- columnas jsonb.
--
-- Seguridad de despliegue: validar una FK o CHECK falla si ya hay filas
-- huérfanas/malformadas, y una migración fallida deja el arranque colgado. Por
-- eso cada validación va protegida: si hay datos que la incumplen se emite un
-- WARNING (la constraint sigue activa para todo INSERT/UPDATE nuevo) y la
-- validación queda pendiente de limpiar los datos y repetirse a mano con
--   ALTER TABLE <t> VALIDATE CONSTRAINT <c>;

ALTER TABLE tecnico ADD CONSTRAINT ck_tecnico_categorias_array
    CHECK (jsonb_typeof(categorias_servicio) = 'array') NOT VALID;
ALTER TABLE tecnico ADD CONSTRAINT ck_tecnico_certificaciones_array
    CHECK (jsonb_typeof(certificaciones) = 'array') NOT VALID;
ALTER TABLE ot ADD CONSTRAINT ck_ot_evidencia_array
    CHECK (jsonb_typeof(evidencia_urls) = 'array') NOT VALID;
ALTER TABLE ot ADD CONSTRAINT ck_ot_diagnostico_objeto
    CHECK (jsonb_typeof(diagnostico) = 'object') NOT VALID;
ALTER TABLE ot ADD CONSTRAINT ck_ot_presupuesto_objeto
    CHECK (jsonb_typeof(presupuesto) = 'object') NOT VALID;

DO $$
DECLARE
    c record;
BEGIN
    FOR c IN
        SELECT conrelid::regclass AS tabla, conname
        FROM pg_constraint
        WHERE NOT convalidated
          AND contype IN ('f', 'c')
          AND connamespace = current_schema()::regnamespace
    LOOP
        BEGIN
            EXECUTE format('ALTER TABLE %s VALIDATE CONSTRAINT %I', c.tabla, c.conname);
        EXCEPTION WHEN OTHERS THEN
            RAISE WARNING 'V27: no se pudo validar % en %: % (la constraint sigue activa para datos nuevos)',
                c.conname, c.tabla, SQLERRM;
        END;
    END LOOP;
END
$$;
