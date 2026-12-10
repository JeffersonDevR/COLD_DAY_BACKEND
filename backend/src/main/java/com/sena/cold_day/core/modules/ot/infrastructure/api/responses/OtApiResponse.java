package com.sena.cold_day.core.modules.ot.infrastructure.api.responses;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Diagnostico;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.MotivoCancelacion;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Presupuesto;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Prioridad;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.shared.domain.Point;

/**
 * API view of an OT: identifiers are plain UUID strings and the state is an
 * enum name. {@code codigo} is the human-readable handle ({@code OT-YYYY-####});
 * {@code id} stays the identity every endpoint is addressed by.
 */
public record OtApiResponse(
        String id,
        String codigo,
        String clienteId,
        String tecnicoId,
        EstadoOt estado,
        // Prioridad real de la orden, requerida en el JSON (MEDIA por defecto).
        Prioridad prioridad,
        CategoriaServicio categoriaServicio,
        String descripcionFalla,
        String direccion,
        double radioKm,
        Instant creadaEn,
        ActorOt canceladaPor,
        MotivoCancelacion motivoCancelacion,
        BigDecimal tarifaVisita,
        boolean visitaPagada,
        Diagnostico diagnostico,
        Presupuesto presupuesto,
        Double latitud,
        Double longitud,
        String clienteNombre,
        String tecnicoNombre,
        String tecnicoTelefono,
        // Solo en el detalle que lee el tecnico asignado con la orden en curso.
        String clienteTelefono,
        int auxiliaresRequeridos,
        String medioPagoVisita,
        Integer calificacionEstrellas,
        String calificacionComentario,
        Instant calificacionEn,
        // Signed warranty acta (V11). The signature data URL itself is NOT
        // exposed here: it can reach ~1 MB and every OT read would carry it.
        // Only the fact that it exists, the server-issued verification code and
        // the signing instant travel on the OT projection; the ink is fetched
        // by whoever needs to render the document.
        boolean actaFirmada,
        String actaCodigoVerificacion,
        Instant actaFirmadaEn,
        // Instant the technician confirmed the arrival on site (RF-F1-14).
        // Arrival is a fact and not a transition, so there is no state to read
        // it from: without this field the client had no way of knowing that
        // the technician was already at the door.
        Instant llegadaEn,
        // Append-only state history of the order (RNF-09), oldest entry first.
        // It rides with the OT so the client can render the audit trail from
        // the read it already makes.
        List<HistorialEstadoApiResponse> historial) {

    public static OtApiResponse from(OtResponse response) {
        return from(response, null, null, null, null);
    }

    /** Listado enriquecido con los nombres legibles de cliente y técnico. */
    public static OtApiResponse from(OtResponse response, String clienteNombre, String tecnicoNombre) {
        return from(response, clienteNombre, tecnicoNombre, null, null);
    }

    /**
     * Detalle enriquecido: además del nombre, el teléfono del técnico asignado.
     * Es lo que la app móvil necesita para ofrecer "Llamar" sin inventar datos.
     */
    public static OtApiResponse from(OtResponse response, String clienteNombre, String tecnicoNombre,
            String tecnicoTelefono) {
        return from(response, clienteNombre, tecnicoNombre, tecnicoTelefono, null);
    }

    /** Detalle para el tecnico asignado: suma el telefono del cliente. */
    public static OtApiResponse from(OtResponse response, String clienteNombre, String tecnicoNombre,
            String tecnicoTelefono, String clienteTelefono) {
        Point ubicacion = response.ubicacion();
        return new OtApiResponse(
                response.id() == null ? null : response.id().valor().toString(),
                response.codigo() == null ? null : response.codigo().valor(),
                response.clienteId() == null ? null : response.clienteId().valor().toString(),
                response.tecnicoId() == null ? null : response.tecnicoId().valor().toString(),
                response.estado(), response.prioridad(), response.categoriaServicio(), response.descripcionFalla(),
                response.direccion(), response.radioKm(), response.creadaEn(), response.canceladaPor(),
                response.motivoCancelacion(), response.tarifaVisita(), response.visitaPagada(),
                response.diagnostico(),
                response.presupuesto(),
                ubicacion == null ? null : ubicacion.latitud(),
                ubicacion == null ? null : ubicacion.longitud(),
                clienteNombre, tecnicoNombre, tecnicoTelefono, clienteTelefono,
                response.auxiliaresRequeridos(),
                response.medioPagoVisita(), response.calificacionEstrellas(), response.calificacionComentario(),
                response.calificacionEn(), response.actaFirmada(), response.actaCodigoVerificacion(),
                response.actaFirmadaEn(), response.llegadaEn(),
                response.historial().stream().map(HistorialEstadoApiResponse::from).toList());
    }
}
