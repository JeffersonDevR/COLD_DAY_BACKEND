package com.sena.cold_day.core.modules.administracion.domain.aggregates;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;

/**
 * Liquidacion de un cierre en efectivo/transferencia (RF-F1-23/24/26, CU-12/13).
 *
 * <p>El tecnico registra monto y medio al cierre de la OT; el sistema calcula la
 * comision de intermediacion y el tecnico queda bloqueado hasta que el
 * administrador apruebe el comprobante de consignacion.
 */
public class Liquidacion {

    private static final String REVOCADA = "REVOCADA";

    private LiquidacionId id;
    private OtId otId;
    private TecnicoId tecnicoId;
    private BigDecimal montoCobrado;
    private MedioPago medioPago;
    private BigDecimal porcentajeComision;
    private BigDecimal valorComision;
    private EstadoLiquidacion estado;
    private String comprobanteUrl;
    private String motivoRechazo;
    private Instant creadaEn;
    private Instant verificadaEn;
    private ArchivoAdjunto archivo;
    /** Quién aprobó: {@code SISTEMA} (aprobación automática), {@code PERSONA} o {@code PASARELA} (el cliente pagó en línea); {@code REVOCADA} si se retiró la aprobación; null si nunca se aprobó. */
    private String aprobadaPor;

    private Liquidacion() {
    }

    /**
     * Registra el cobro manual del tecnico (RF-F1-26) y calcula la comision
     * (RF-F1-23). Nace en {@code PENDIENTE_CONSIGNACION}.
     */
    public static Liquidacion registrar(OtId otId, TecnicoId tecnicoId, BigDecimal montoCobrado,
            MedioPago medioPago, BigDecimal porcentajeComision, Instant ahora) {
        if (otId == null) {
            throw new IllegalArgumentException("La orden de trabajo es requerida");
        }
        if (tecnicoId == null) {
            throw new IllegalArgumentException("El tecnico es requerido");
        }
        if (montoCobrado == null || montoCobrado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto cobrado debe ser positivo");
        }
        if (medioPago == null) {
            throw new IllegalArgumentException("El medio de pago es requerido");
        }
        if (porcentajeComision == null || porcentajeComision.compareTo(BigDecimal.ZERO) < 0
                || porcentajeComision.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("El porcentaje de comision debe estar entre 0 y 1");
        }
        if (ahora == null) {
            throw new IllegalArgumentException("El momento de registro es requerido");
        }
        Liquidacion liquidacion = new Liquidacion();
        liquidacion.id = LiquidacionId.nueva();
        liquidacion.otId = otId;
        liquidacion.tecnicoId = tecnicoId;
        liquidacion.montoCobrado = montoCobrado;
        liquidacion.medioPago = medioPago;
        liquidacion.porcentajeComision = porcentajeComision;
        liquidacion.valorComision = montoCobrado.multiply(porcentajeComision)
                .setScale(2, RoundingMode.HALF_UP);
        liquidacion.estado = EstadoLiquidacion.PENDIENTE_CONSIGNACION;
        liquidacion.creadaEn = ahora;
        return liquidacion;
    }

    /**
     * Registra el cobro con la comision ya calculada por el reparto (mano de obra
     * y repuestos con porcentajes distintos). {@code porcentajeComision} queda como
     * el del tecnico, de referencia.
     */
    public static Liquidacion registrarConComision(OtId otId, TecnicoId tecnicoId, BigDecimal montoCobrado,
            MedioPago medioPago, BigDecimal porcentajeComision, BigDecimal valorComision, Instant ahora) {
        Liquidacion liquidacion = registrar(otId, tecnicoId, montoCobrado, medioPago, porcentajeComision, ahora);
        if (valorComision == null || valorComision.signum() < 0 || valorComision.compareTo(montoCobrado) > 0) {
            throw new IllegalArgumentException("La comision debe estar entre cero y el monto cobrado");
        }
        liquidacion.valorComision = valorComision.setScale(2, RoundingMode.HALF_UP);
        return liquidacion;
    }

    @SuppressWarnings("java:S107") // Rehidratacion de persistencia: requiere el estado completo del agregado.
    public static Liquidacion reconstituir(LiquidacionId id, OtId otId, TecnicoId tecnicoId,
            BigDecimal montoCobrado, MedioPago medioPago, BigDecimal porcentajeComision,
            BigDecimal valorComision, EstadoLiquidacion estado, String comprobanteUrl,
            String motivoRechazo, Instant creadaEn, Instant verificadaEn) {
        return reconstituir(id, otId, tecnicoId, montoCobrado, medioPago, porcentajeComision, valorComision,
                estado, comprobanteUrl, motivoRechazo, creadaEn, verificadaEn, null);
    }

    @SuppressWarnings("java:S107") // Rehidratacion de persistencia: requiere el estado completo del agregado.
    public static Liquidacion reconstituir(LiquidacionId id, OtId otId, TecnicoId tecnicoId,
            BigDecimal montoCobrado, MedioPago medioPago, BigDecimal porcentajeComision,
            BigDecimal valorComision, EstadoLiquidacion estado, String comprobanteUrl,
            String motivoRechazo, Instant creadaEn, Instant verificadaEn, ArchivoAdjunto archivo) {
        return reconstituir(id, otId, tecnicoId, montoCobrado, medioPago, porcentajeComision, valorComision,
                estado, comprobanteUrl, motivoRechazo, creadaEn, verificadaEn, archivo, null);
    }

    @SuppressWarnings("java:S107") // Rehidratacion de persistencia: requiere el estado completo del agregado.
    public static Liquidacion reconstituir(LiquidacionId id, OtId otId, TecnicoId tecnicoId,
            BigDecimal montoCobrado, MedioPago medioPago, BigDecimal porcentajeComision,
            BigDecimal valorComision, EstadoLiquidacion estado, String comprobanteUrl,
            String motivoRechazo, Instant creadaEn, Instant verificadaEn, ArchivoAdjunto archivo,
            String aprobadaPor) {
        Liquidacion liquidacion = new Liquidacion();
        liquidacion.id = id;
        liquidacion.otId = otId;
        liquidacion.tecnicoId = tecnicoId;
        liquidacion.montoCobrado = montoCobrado;
        liquidacion.medioPago = medioPago;
        liquidacion.porcentajeComision = porcentajeComision;
        liquidacion.valorComision = valorComision;
        liquidacion.estado = estado;
        liquidacion.comprobanteUrl = comprobanteUrl;
        liquidacion.motivoRechazo = motivoRechazo;
        liquidacion.creadaEn = creadaEn;
        liquidacion.verificadaEn = verificadaEn;
        liquidacion.archivo = archivo;
        liquidacion.aprobadaPor = aprobadaPor;
        return liquidacion;
    }

    /** El archivo del comprobante solo se adjunta/reemplaza en PENDIENTE_CONSIGNACION o RECHAZADA. */
    public boolean admiteArchivo() {
        return estado == EstadoLiquidacion.PENDIENTE_CONSIGNACION || estado == EstadoLiquidacion.RECHAZADA;
    }

    /** Adjunta o reemplaza el archivo del comprobante: solo si {@link #admiteArchivo()}. */
    public void adjuntarArchivo(ArchivoAdjunto nuevo) {
        if (nuevo == null) {
            throw new IllegalArgumentException("El archivo es requerido");
        }
        exigirAdmiteArchivo();
        this.archivo = nuevo;
    }

    /** Llamar antes de guardar el archivo en el bucket para no dejar objetos huerfanos. */
    public void exigirAdmiteArchivo() {
        if (!admiteArchivo()) {
            throw new IllegalStateException(
                    "Solo se puede adjuntar el archivo en PENDIENTE_CONSIGNACION o RECHAZADA, estado actual: "
                            + estado);
        }
    }

    public boolean tieneArchivo() {
        return archivo != null;
    }

    public ArchivoAdjunto getArchivo() {
        return archivo;
    }

    /**
     * El tecnico carga la foto del comprobante (RF-F1-24) y la liquidacion pasa
     * a verificacion del administrador. Puede recargarse tras un rechazo.
     */
    public void cargarComprobante(String comprobanteUrl) {
        if (comprobanteUrl == null || comprobanteUrl.isBlank()) {
            throw new IllegalArgumentException("La URL del comprobante es requerida");
        }
        if (estado != EstadoLiquidacion.PENDIENTE_CONSIGNACION
                && estado != EstadoLiquidacion.RECHAZADA) {
            throw new IllegalStateException(
                    "Solo se puede cargar el comprobante en PENDIENTE_CONSIGNACION o RECHAZADA, estado actual: "
                            + estado);
        }
        if (!tieneArchivo()) {
            throw new IllegalStateException("Adjunta el comprobante (foto o PDF) antes de enviar la referencia");
        }
        this.comprobanteUrl = comprobanteUrl;
        this.motivoRechazo = null;
        this.estado = EstadoLiquidacion.EN_VERIFICACION;
    }

    /** El administrador aprueba el soporte y libera al tecnico (CU-13). */
    public void aprobar(Instant ahora) {
        aprobarPor("PERSONA", ahora);
    }

    /** Aprobación automática (temporal, mientras no hay pasarela de pagos): queda marcada como SISTEMA. */
    public void aprobarAutomaticamente(Instant ahora) {
        aprobarPor("SISTEMA", ahora);
    }

    /**
     * El cliente pago en linea: la plataforma ya tiene el dinero y retiene su comision,
     * asi que el tecnico no tiene nada que consignar. Con un comprobante en revision
     * decide una persona.
     */
    public void saldarPorPasarela(Instant ahora) {
        if (!admiteArchivo()) {
            throw new IllegalStateException(
                    "Solo se puede saldar en PENDIENTE_CONSIGNACION o RECHAZADA, estado actual: " + estado);
        }
        this.estado = EstadoLiquidacion.APROBADA;
        this.aprobadaPor = "PASARELA";
        this.motivoRechazo = null;
        this.verificadaEn = ahora;
    }

    private void aprobarPor(String quien, Instant ahora) {
        if (estado != EstadoLiquidacion.EN_VERIFICACION) {
            throw new IllegalStateException(
                    "Solo se puede aprobar en EN_VERIFICACION, estado actual: " + estado);
        }
        this.estado = EstadoLiquidacion.APROBADA;
        this.aprobadaPor = quien;
        this.motivoRechazo = null;
        this.verificadaEn = ahora;
    }

    /** Admin/Contable retiran una aprobación: pasa a RECHAZADA con motivo y el técnico debe volver a bloquearse. */
    public void revocar(String motivo, Instant ahora) {
        if (estado != EstadoLiquidacion.APROBADA) {
            throw new IllegalStateException("Solo se puede revocar en APROBADA, estado actual: " + estado);
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("El motivo de la revocación es requerido");
        }
        this.estado = EstadoLiquidacion.RECHAZADA;
        this.motivoRechazo = motivo;
        this.aprobadaPor = REVOCADA;
        this.verificadaEn = ahora;
    }

    /** El administrador rechaza el soporte; el tecnico sigue bloqueado (CU-13, 2a). */
    public void rechazar(String motivo, Instant ahora) {
        if (estado != EstadoLiquidacion.EN_VERIFICACION) {
            throw new IllegalStateException(
                    "Solo se puede rechazar en EN_VERIFICACION, estado actual: " + estado);
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("El motivo del rechazo es requerido");
        }
        this.estado = EstadoLiquidacion.RECHAZADA;
        this.motivoRechazo = motivo;
        this.verificadaEn = ahora;
    }

    /** Una aprobación retirada no vuelve a aprobarse sola: el siguiente comprobante lo revisa una persona. */
    public boolean fueRevocada() {
        return REVOCADA.equals(aprobadaPor);
    }

    public String getAprobadaPor() {
        return aprobadaPor;
    }

    public LiquidacionId getId() {
        return id;
    }

    public OtId getOtId() {
        return otId;
    }

    public TecnicoId getTecnicoId() {
        return tecnicoId;
    }

    public BigDecimal getMontoCobrado() {
        return montoCobrado;
    }

    public MedioPago getMedioPago() {
        return medioPago;
    }

    public BigDecimal getPorcentajeComision() {
        return porcentajeComision;
    }

    public BigDecimal getValorComision() {
        return valorComision;
    }

    public EstadoLiquidacion getEstado() {
        return estado;
    }

    public String getComprobanteUrl() {
        return comprobanteUrl;
    }

    public String getMotivoRechazo() {
        return motivoRechazo;
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }

    public Instant getVerificadaEn() {
        return verificadaEn;
    }
}
