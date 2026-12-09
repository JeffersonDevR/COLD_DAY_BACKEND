package com.sena.cold_day.core.modules.ot.infrastructure.persistence;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;

public interface SpringDataOtRepository extends JpaRepository<OtJpaEntity, UUID> {

    List<OtJpaEntity> findByEstado(EstadoOt estado);

    List<OtJpaEntity> findByEstadoIn(Collection<EstadoOt> estados);

    List<OtJpaEntity> findByClienteId(UUID clienteId);

    List<OtJpaEntity> findByClienteIdOrderByCreadaEnDesc(UUID clienteId, org.springframework.data.domain.Pageable pagina);

    List<OtJpaEntity> findByTecnicoIdOrderByCreadaEnDesc(UUID tecnicoId, org.springframework.data.domain.Pageable pagina);

    List<OtJpaEntity> findByTecnicoId(UUID tecnicoId);

    List<OtJpaEntity> findByEstadoAndVentanaExpiraEnLessThanEqual(EstadoOt estado, Instant ahora);

    /**
     * Atomic cross-offer gate (design D5): exactly one concurrent accept can
     * flip the OT to {@code ASIGNADA}. Returns 1 for the winner, 0 otherwise.
     *
     * <p>The auxiliar count rides this single conditional {@code UPDATE} as one
     * more {@code SET} item (design AD2): with {@code clearAutomatically=true} a
     * second write on the {@code @Version} aggregate would race the cleared
     * persistence context, so the winner's only write must already carry it.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OtJpaEntity o SET o.estado = :destino, o.tecnicoId = :tecnicoId, "
            + "o.asignadaEn = :ahora, o.radioKm = :radioKm, "
            + "o.auxiliaresRequeridos = :auxiliaresRequeridos, "
            // A9: un UPDATE masivo NO incrementa @Version por si solo. Sin esto, el
            // agregado que otro hilo cargo antes de la asignacion seguia "vigente" y
            // su save posterior revertia la asignacion (lost update).
            + "o.version = o.version + 1 "
            + "WHERE o.id = :id AND o.estado = :origen")
    int asignarSiDisponible(@Param("id") UUID id, @Param("tecnicoId") UUID tecnicoId,
            @Param("ahora") Instant ahora, @Param("radioKm") double radioKm,
            @Param("auxiliaresRequeridos") int auxiliaresRequeridos,
            @Param("origen") EstadoOt origen, @Param("destino") EstadoOt destino);
}
