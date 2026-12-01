package com.sena.cold_day.core.modules.administracion.domain.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;

/** El archivo del comprobante solo se adjunta/reemplaza en PENDIENTE_CONSIGNACION o RECHAZADA. */
class LiquidacionArchivoTest {

    private static final Instant AHORA = Instant.parse("2026-11-28T10:00:00Z");
    private static final ArchivoAdjunto ARCHIVO = new ArchivoAdjunto("comprobantes/x/a.pdf", "application/pdf", AHORA);

    private Liquidacion nueva() {
        return Liquidacion.registrar(OtId.nueva(), TecnicoId.nueva(), new BigDecimal("100000"),
                MedioPago.EFECTIVO, new BigDecimal("0.10"), AHORA);
    }

    @Test
    void nacesSinArchivoYPermiteAdjuntarEnPendiente() {
        Liquidacion l = nueva();
        assertThat(l.tieneArchivo()).isFalse();

        l.adjuntarArchivo(ARCHIVO);

        assertThat(l.tieneArchivo()).isTrue();
        assertThat(l.getArchivo()).isEqualTo(ARCHIVO);
    }

    @Test
    void permiteReemplazarTrasUnRechazo() {
        Liquidacion l = nueva();
        l.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
        l.cargarComprobante("REF-1");
        l.rechazar("Borroso", AHORA);

        l.adjuntarArchivo(ARCHIVO);

        assertThat(l.tieneArchivo()).isTrue();
    }

    @Test
    void noPermiteAdjuntarEnVerificacionNiAprobada() {
        Liquidacion enVerificacion = nueva();
        enVerificacion.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
        enVerificacion.cargarComprobante("REF-1");
        assertThatThrownBy(() -> enVerificacion.adjuntarArchivo(ARCHIVO)).isInstanceOf(IllegalStateException.class);

        Liquidacion aprobada = nueva();
        aprobada.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
        aprobada.cargarComprobante("REF-1");
        aprobada.aprobar(AHORA);
        assertThatThrownBy(() -> aprobada.adjuntarArchivo(ARCHIVO)).isInstanceOf(IllegalStateException.class);
    }
}
