package com.sena.cold_day.core.modules.maps.domain.services;

import java.util.List;
import java.util.Optional;

import com.sena.cold_day.core.modules.maps.domain.model.DireccionGeocodificada;
import com.sena.cold_day.core.modules.maps.domain.model.Ruta;
import com.sena.cold_day.core.modules.maps.domain.model.RutaCalculada;
import com.sena.cold_day.core.modules.maps.domain.model.SugerenciaDireccion;

/**
 * Puerto de salida hacia el proveedor de mapas (Mapbox). La implementación vive en
 * infrastructure/mapbox y es la única que conoce el token del servidor.
 */
public interface MapsPort {

    Optional<DireccionGeocodificada> geocodificar(String direccion);

    Optional<DireccionGeocodificada> inversa(double latitud, double longitud);

    List<SugerenciaDireccion> autocompletar(String texto, Double sesgoLat, Double sesgoLng);

    Optional<RutaCalculada> distancia(double origenLat, double origenLng, double destinoLat, double destinoLng);

    /**
     * Ruta real por calles. Devuelve {@code Optional.empty()}
     * cuando el proveedor responde "sin ruta" ({@code NoRoute}), es decir
     * cuando no existe una ruta conduccible entre los dos puntos.
     */
    Optional<Ruta> ruta(double origenLat, double origenLng, double destinoLat, double destinoLng);
}
