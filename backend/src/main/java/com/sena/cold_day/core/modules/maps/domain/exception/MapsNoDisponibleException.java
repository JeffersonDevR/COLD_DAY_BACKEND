package com.sena.cold_day.core.modules.maps.domain.exception;

/**
 * Mapbox no está disponible: módulo deshabilitado
 * (MAPBOX_ENABLED=false) o sin token del servidor (MAPBOX_ACCESS_TOKEN vacío).
 * El controller la traduce a 503 con el archivo exacto donde poner la clave.
 */
public class MapsNoDisponibleException extends RuntimeException {

    public MapsNoDisponibleException(String message) {
        super(message);
    }

    public static MapsNoDisponibleException sinClave() {
        return new MapsNoDisponibleException(
                "Mapbox no configurado: define MAPBOX_ACCESS_TOKEN en backend/.env "
                        + "(ver backend/.env.example) o como variable de entorno.");
    }

    public static MapsNoDisponibleException deshabilitado() {
        return new MapsNoDisponibleException(
                "Mapbox deshabilitado: pon MAPBOX_ENABLED=true en backend/.env.");
    }
}
