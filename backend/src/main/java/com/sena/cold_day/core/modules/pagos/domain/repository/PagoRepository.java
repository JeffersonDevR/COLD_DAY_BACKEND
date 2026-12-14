package com.sena.cold_day.core.modules.pagos.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.PagoId;

public interface PagoRepository {

    Pago save(Pago pago);

    Optional<Pago> buscarPorId(PagoId id);

    Optional<Pago> buscarPorReferenciaExterna(String referenciaExterna);

    Optional<Pago> buscarPorIdempotencyKey(String idempotencyKey);

    List<Pago> buscarPorOt(UUID otId);
}
