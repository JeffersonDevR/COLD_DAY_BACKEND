-- Quién aprobó la consignación: SISTEMA (aprobación automática de desarrollo) o PERSONA. Nulo si no está aprobada.
ALTER TABLE liquidacion ADD COLUMN IF NOT EXISTS aprobada_por VARCHAR(10);
