package com.sena.cold_day.core.modules.tecnicos.domain.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.tecnicos.domain.entities.Certificacion;
import com.sena.cold_day.core.shared.domain.Point;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.DocumentacionIncompletaException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.EspecialidadesRequeridasException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoAsignadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoNoValidadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;

class TecnicoTest {

    private static Tecnico aprobado(EstadoOperativo operativo) {
        return Tecnico.reconstituir(TecnicoId.nueva(), 7L, "123", Set.of(CategoriaServicio.REFRIGERACION),
                operativo, EstadoValidacion.APROBADO, null, Set.of(), true, null, false, null);
    }

    @Test
    void cambiarLaIdentificacionQuitaLaAprobacion() {
        Tecnico tecnico = aprobado(EstadoOperativo.DISPONIBLE);

        tecnico.actualizarDatosValidados("999", tecnico.getCategoriasServicio(), tecnico.getCertificaciones());

        assertThat(tecnico.getNumeroIdentificacion()).isEqualTo("999");
        assertThat(tecnico.getCategoriasServicio()).containsExactly(CategoriaServicio.REFRIGERACION);
        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.PENDIENTE);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
    }

    @Test
    void editarElPerfilNoBorraElBloqueoPorLiquidacion() {
        Tecnico tecnico = aprobado(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);

        tecnico.actualizarEspecialidades(Set.of(CategoriaServicio.ELECTRICIDAD));

        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.PENDIENTE);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
    }

    @Test
    void unRechazadoQueCorrigeSusDatosVuelveARevision() {
        Tecnico tecnico = aprobado(EstadoOperativo.FUERA_DE_SERVICIO);
        tecnico.rechazarValidacion("Cedula ilegible");

        tecnico.actualizarDatosValidados("999", tecnico.getCategoriasServicio(), tecnico.getCertificaciones());

        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.PENDIENTE);
        assertThat(tecnico.getMotivoRechazoValidacion()).isNull();
    }

    @Test
    void startsPendingAndOutOfServiceUntilApproved() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());

        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.PENDIENTE);
        assertThat(tecnico.getUsuarioId()).isEqualTo(7L);
        assertThat(tecnico.getCategoriasServicio()).containsExactly(CategoriaServicio.REFRIGERACION);
        java.util.Set<CategoriaServicio> categorias = tecnico.getCategoriasServicio();
        assertThatThrownBy(categorias::clear)
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void theValidationGateBlocksOperativeChangesBeforeApproval() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());

        assertThatThrownBy(() -> tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE))
                .isInstanceOf(TecnicoNoValidadoException.class);
        assertThatThrownBy(tecnico::aceptarOrden)
                .isInstanceOf(TecnicoNoValidadoException.class);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
    }

    @Test
    void approvalUnblocksTheOperativeStateButKeepsItOutOfService() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());

        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));

        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.APROBADO);
        assertThat(tecnico.getMotivoRechazoValidacion()).isNull();
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);

        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);

        tecnico.aceptarOrden();
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.OCUPADO);
    }

    @Test
    void rejectionForcesOutOfServiceAndKeepsTheReason() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);

        tecnico.rechazarValidacion("Documentos vencidos");

        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.RECHAZADO);
        assertThat(tecnico.getMotivoRechazoValidacion()).isEqualTo("Documentos vencidos");
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
        assertThatThrownBy(() -> tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE))
                .isInstanceOf(TecnicoNoValidadoException.class);
    }

    @Test
    void occupiedTechnicianCannotChangeState() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.OCUPADO);

        assertThatThrownBy(() -> tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE))
                .isInstanceOf(TecnicoAsignadoException.class);
    }

    @Test
    void liberarOrdenReturnsAnOccupiedApprovedTechnicianToDisponible() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);
        tecnico.aceptarOrden();
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.OCUPADO);

        tecnico.liberarOrden();

        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);
    }

    @Test
    void liberarOrdenDoesNotReviveANonApprovedTechnician() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);
        tecnico.aceptarOrden();
        tecnico.suspenderPorVencimiento();

        tecnico.liberarOrden();

        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
    }

    @Test
    void liberarOrdenKeepsAnAvailableTechnicianUntouched() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);

        tecnico.liberarOrden();

        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);
    }

    @Test
    void managesCertificationsThroughAggregateBehavior() {
        Certificacion certification = new Certificacion("Tecnico", "SENA", LocalDate.of(2027, 1, 31));
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());

        tecnico.agregarCertificacion(certification);
        tecnico.eliminarCertificacion(certification);

        assertThat(tecnico.getCertificaciones()).isEmpty();
    }

    @Test
    void approvalIsDeniedWhenACertificationIsExpired() {
        Certificacion expired = new Certificacion("Tecnico", "SENA",
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 12, 31));
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of(expired));
        LocalDate hoy = LocalDate.of(2026, 1, 1);

        assertThatThrownBy(() -> tecnico.aprobarValidacion(hoy))
                .isInstanceOf(DocumentacionIncompletaException.class);
        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.PENDIENTE);
    }

    @Test
    void approvalSucceedsWhenEveryCertificationIsVigente() {
        Certificacion vigente = new Certificacion("Tecnico", "SENA",
                LocalDate.of(2024, 1, 1), LocalDate.of(2027, 1, 1));
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of(vigente));

        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));

        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.APROBADO);
    }

    @Test
    void suspenderPorVencimientoSuspendsAndForcesOutOfService() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);

        tecnico.suspenderPorVencimiento();

        assertThat(tecnico.getEstadoValidacion()).isEqualTo(EstadoValidacion.SUSPENDIDO);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
        assertThatThrownBy(() -> tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE))
                .isInstanceOf(TecnicoNoValidadoException.class);
    }

    @Test
    void capturesLocationAndStartsTracking() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        Point bogota = new Point(4.6, -74.0);
        Instant ahora = Instant.parse("2026-01-01T10:15:30Z");

        tecnico.actualizarUbicacion(bogota, ahora);

        assertThat(tecnico.getUbicacion()).isEqualTo(bogota);
        assertThat(tecnico.isTrackingActivo()).isTrue();
        assertThat(tecnico.getUbicacionActualizadaEn()).isEqualTo(ahora);
    }

    @Test
    void deactivatingTrackingRetainsTheFinalCoordinates() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        Point bogota = new Point(4.6, -74.0);
        Instant ahora = Instant.parse("2026-01-01T10:15:30Z");
        tecnico.actualizarUbicacion(bogota, ahora);

        tecnico.desactivarTracking();

        assertThat(tecnico.isTrackingActivo()).isFalse();
        assertThat(tecnico.getUbicacion()).isEqualTo(bogota);
        assertThat(tecnico.getUbicacionActualizadaEn()).isEqualTo(ahora);
    }

    @Test
    void updatingLocationWhileTrackingWasOffReactivatesTracking() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.actualizarUbicacion(new Point(4.6, -74.0), Instant.parse("2026-01-01T10:00:00Z"));
        tecnico.desactivarTracking();

        Point medellin = new Point(6.24, -75.58);
        Instant segunda = Instant.parse("2026-01-02T08:00:00Z");
        tecnico.actualizarUbicacion(medellin, segunda);

        assertThat(tecnico.isTrackingActivo()).isTrue();
        assertThat(tecnico.getUbicacion()).isEqualTo(medellin);
        assertThat(tecnico.getUbicacionActualizadaEn()).isEqualTo(segunda);
    }

    @Test
    void rejectsANullLocationCapture() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        Instant momento = Instant.parse("2026-01-01T10:00:00Z");

        assertThatThrownBy(() -> tecnico.actualizarUbicacion(null, momento))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aFreshTechnicianHasNoLocationAndTrackingOff() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());

        assertThat(tecnico.getUbicacion()).isNull();
        assertThat(tecnico.isTrackingActivo()).isFalse();
        assertThat(tecnico.getUbicacionActualizadaEn()).isNull();
    }

    @Test
    void aPositionReportedInsideTheTtlReportsAsFresh() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.actualizarUbicacion(new Point(4.6, -74.0), Instant.parse("2026-01-01T10:00:00Z"));

        // One push before the window closes: still live tracking.
        assertThat(tecnico.reportaUbicacionVigente(Instant.parse("2026-01-01T10:01:30Z"))).isTrue();
    }

    @Test
    void aPositionOlderThanTheTtlDoesNotReport() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.actualizarUbicacion(new Point(4.6, -74.0), Instant.parse("2026-01-01T10:00:00Z"));

        assertThat(tecnico.reportaUbicacionVigente(Instant.parse("2026-01-01T10:05:00Z"))).isFalse();
    }

    @Test
    void aPositionReportedWithTrackingOffDoesNotReport() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.actualizarUbicacion(new Point(4.6, -74.0), Instant.parse("2026-01-01T10:00:00Z"));
        tecnico.desactivarTracking();

        assertThat(tecnico.reportaUbicacionVigente(Instant.parse("2026-01-01T10:00:30Z"))).isFalse();
    }

    @Test
    void aStoredCoordinatesWithNoTimestampDoesNotReport() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        // Reconstructed from persistence with a position but no timestamp, and
        // tracking may be on: without an instant freshness cannot be decided.
        Tecnico reconstituido = Tecnico.reconstituir(tecnico.getId(), 7L, "123", Set.of(), null, null, null,
                Set.of(), true, new Point(4.6, -74.0), true, null);

        assertThat(reconstituido.reportaUbicacionVigente(Instant.parse("2026-01-01T10:00:00Z"))).isFalse();
    }

    @Test
    void aPositionReportedAtTheExactTtlEdgeAlreadyCountsAsStale() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        Instant reportado = Instant.parse("2026-01-01T10:00:00Z");
        tecnico.actualizarUbicacion(new Point(4.6, -74.0), reportado);

        // The rule requires the timestamp to be strictly AFTER the cut-off, so an
        // age of exactly UBICACION_VIGENCIA is already stale.
        assertThat(tecnico.reportaUbicacionVigente(reportado.plus(Tecnico.UBICACION_VIGENCIA))).isFalse();
        // One nanosecond inside the window still reports.
        assertThat(tecnico.reportaUbicacionVigente(
                reportado.plus(Tecnico.UBICACION_VIGENCIA).minusNanos(1))).isTrue();
    }

    @Test
    void aFreshTechnicianDoesNotReportALocation() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());

        assertThat(tecnico.reportaUbicacionVigente(Instant.parse("2026-01-01T10:00:00Z"))).isFalse();
    }

    @Test
    void rejectsANullReferenceInstantWhenDecidingFreshness() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(), Set.of());
        tecnico.actualizarUbicacion(new Point(4.6, -74.0), Instant.parse("2026-01-01T10:00:00Z"));

        assertThatThrownBy(() -> tecnico.reportaUbicacionVigente(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void actualizarEspecialidadesRejectsANullSet() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());

        assertThatThrownBy(() -> tecnico.actualizarEspecialidades(null))
                .isInstanceOf(EspecialidadesRequeridasException.class);
        assertThat(tecnico.getCategoriasServicio()).containsExactly(CategoriaServicio.REFRIGERACION);
    }

    @Test
    void actualizarEspecialidadesRejectsAnEmptySet() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());

        assertThatThrownBy(() -> tecnico.actualizarEspecialidades(Set.of()))
                .isInstanceOf(EspecialidadesRequeridasException.class);
        assertThat(tecnico.getCategoriasServicio()).containsExactly(CategoriaServicio.REFRIGERACION);
    }

    @Test
    void actualizarEspecialidadesReplacesTheSet() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());

        tecnico.actualizarEspecialidades(
                Set.of(CategoriaServicio.ELECTRICIDAD, CategoriaServicio.LAVADORAS));

        assertThat(tecnico.getCategoriasServicio()).containsExactlyInAnyOrder(
                CategoriaServicio.ELECTRICIDAD, CategoriaServicio.LAVADORAS);
    }

    @Test
    void actualizarEspecialidadesAcceptsASingleElement() {
        Tecnico tecnico = Tecnico.crear(7L, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());

        tecnico.actualizarEspecialidades(Set.of(CategoriaServicio.AIRE_ACONDICIONADO));

        assertThat(tecnico.getCategoriasServicio()).containsExactly(CategoriaServicio.AIRE_ACONDICIONADO);
    }
}
