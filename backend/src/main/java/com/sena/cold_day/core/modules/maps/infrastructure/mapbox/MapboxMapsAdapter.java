package com.sena.cold_day.core.modules.maps.infrastructure.mapbox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.databind.JsonNode;
import com.sena.cold_day.core.modules.maps.domain.model.DireccionGeocodificada;
import com.sena.cold_day.core.modules.maps.domain.model.Ruta;
import com.sena.cold_day.core.modules.maps.domain.model.RutaCalculada;
import com.sena.cold_day.core.modules.maps.domain.model.SugerenciaDireccion;
import com.sena.cold_day.core.modules.maps.domain.services.MapsPort;
import com.sena.cold_day.core.modules.maps.infrastructure.config.MapsProperties;

/**
 * Adaptador Mapbox (token de servidor, solo backend): Geocoding v6 y Directions v5.
 *
 * <p>La distancia y la ruta salen de la misma llamada a Directions; la geometría
 * se pide como {@code polyline} (precisión 5), el formato que ya decodifica el
 * frontend. El token viaja en la URL (Mapbox no admite otra forma), por eso un
 * fallo nunca reenvía el mensaje de la excepción de HTTP: incluye la URL entera.
 *
 * <p>Con {@code app.maps.geocodificacion-permanente=true} las búsquedas piden
 * {@code permanent=true}, que Mapbox exige para guardar el resultado (se factura
 * aparte). El autocompletado nunca es permanente.
 */
@Component
public class MapboxMapsAdapter implements MapsPort {

    private static final String GEOCODE_URL = "https://api.mapbox.com/search/geocode/v6";
    private static final String DIRECTIONS_URL = "https://api.mapbox.com/directions/v5/mapbox/driving";

    private static final String PARAM_TOKEN = "access_token";
    private static final String PARAM_LANGUAGE = "language";
    private static final String PARAM_COUNTRY = "country";
    private static final String PARAM_LIMIT = "limit";
    private static final String PARAM_PERMANENT = "permanent";
    private static final String FIELD_FEATURES = "features";
    private static final String FIELD_PROPERTIES = "properties";
    private static final String CODE_OK = "Ok";
    private static final Locale ES_CO = Locale.forLanguageTag("es-CO");

    private final MapsProperties props;
    private final RestClient rest;

    @Autowired
    public MapboxMapsAdapter(MapsProperties props) {
        this(props, buildRestClient(props));
    }

    /** Test seam: lets tests inject a stubbed RestClient. */
    MapboxMapsAdapter(MapsProperties props, RestClient rest) {
        this.props = props;
        this.rest = rest;
    }

    private static RestClient buildRestClient(MapsProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.timeoutMs());
        factory.setReadTimeout(props.timeoutMs());
        return RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public Optional<DireccionGeocodificada> geocodificar(String direccion) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(GEOCODE_URL + "/forward")
                .queryParam("q", direccion)
                .queryParam(PARAM_COUNTRY, props.region().toLowerCase(Locale.ROOT))
                .queryParam(PARAM_LANGUAGE, props.language())
                .queryParam(PARAM_LIMIT, 1);
        return primeraDireccion(geocodificacion(uri));
    }

    @Override
    public Optional<DireccionGeocodificada> inversa(double latitud, double longitud) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(GEOCODE_URL + "/reverse")
                .queryParam("longitude", String.format(Locale.US, "%f", longitud))
                .queryParam("latitude", String.format(Locale.US, "%f", latitud))
                .queryParam(PARAM_LANGUAGE, props.language())
                .queryParam(PARAM_LIMIT, 1);
        return primeraDireccion(geocodificacion(uri));
    }

    @Override
    public List<SugerenciaDireccion> autocompletar(String texto, Double sesgoLat, Double sesgoLng) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(GEOCODE_URL + "/forward")
                .queryParam("q", texto)
                .queryParam("autocomplete", true)
                .queryParam(PARAM_COUNTRY, props.region().toLowerCase(Locale.ROOT))
                .queryParam(PARAM_LANGUAGE, props.language())
                .queryParam(PARAM_LIMIT, 5);
        if (sesgoLat != null && sesgoLng != null) {
            uri.queryParam("proximity", String.format(Locale.US, "%f,%f", sesgoLng, sesgoLat));
        }
        JsonNode raiz = get(uri.queryParam(PARAM_TOKEN, props.apiKey()).build().toUriString());
        List<SugerenciaDireccion> salida = new ArrayList<>();
        for (JsonNode feature : raiz.path(FIELD_FEATURES)) {
            String descripcion = textoDe(feature);
            if (!descripcion.isBlank()) {
                salida.add(new SugerenciaDireccion(descripcion,
                        feature.path(FIELD_PROPERTIES).path("mapbox_id").asText(null)));
            }
        }
        return salida;
    }

    @Override
    public Optional<RutaCalculada> distancia(double origenLat, double origenLng, double destinoLat,
            double destinoLng) {
        return direcciones(origenLat, origenLng, destinoLat, destinoLng, false).map(ruta -> new RutaCalculada(
                ruta.distanciaKm(), ruta.duracionMin(), textoDistancia(ruta.distanciaKm()),
                textoDuracion(ruta.duracionMin())));
    }

    @Override
    public Optional<Ruta> ruta(double origenLat, double origenLng, double destinoLat, double destinoLng) {
        return direcciones(origenLat, origenLng, destinoLat, destinoLng, true);
    }

    private Optional<Ruta> direcciones(double origenLat, double origenLng, double destinoLat, double destinoLng,
            boolean conGeometria) {
        String coordenadas = String.format(Locale.US, "%f,%f;%f,%f", origenLng, origenLat, destinoLng, destinoLat);
        String url = UriComponentsBuilder.fromUriString(DIRECTIONS_URL + "/" + coordenadas)
                .queryParam("geometries", "polyline")
                .queryParam("overview", conGeometria ? "full" : "false")
                .queryParam("alternatives", false)
                .queryParam(PARAM_LANGUAGE, props.language())
                .queryParam(PARAM_TOKEN, props.apiKey())
                .build().toUriString();
        JsonNode raiz = get(url);
        String codigo = raiz.path("code").asText("");
        // "Sin ruta" no es un error del proxy: el controlador lo traduce a 404 y el
        // frontend degrada a línea recta.
        if ("NoRoute".equals(codigo) || "NoSegment".equals(codigo)) {
            return Optional.empty();
        }
        if (!CODE_OK.equals(codigo)) {
            throw new IllegalStateException("Mapbox Directions respondió: " + codigo);
        }
        JsonNode rutas = raiz.path("routes");
        if (!rutas.isArray() || rutas.isEmpty()) {
            return Optional.empty();
        }
        JsonNode primera = rutas.get(0);
        return Optional.of(new Ruta(
                primera.path("distance").asDouble(0) / 1000.0,
                primera.path("duration").asDouble(0) / 60.0,
                primera.path("geometry").asText("")));
    }

    private JsonNode geocodificacion(UriComponentsBuilder uri) {
        if (props.geocodificacionPermanente()) {
            uri.queryParam(PARAM_PERMANENT, true);
        }
        return get(uri.queryParam(PARAM_TOKEN, props.apiKey()).build().toUriString());
    }

    private Optional<DireccionGeocodificada> primeraDireccion(JsonNode raiz) {
        JsonNode features = raiz.path(FIELD_FEATURES);
        if (!features.isArray() || features.isEmpty()) {
            return Optional.empty();
        }
        JsonNode feature = features.get(0);
        JsonNode coordenadas = feature.path("geometry").path("coordinates");
        if (!coordenadas.isArray() || coordenadas.size() < 2) {
            return Optional.empty();
        }
        String direccion = textoDe(feature);
        if (direccion.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new DireccionGeocodificada(direccion, coordenadas.get(1).asDouble(),
                coordenadas.get(0).asDouble(), feature.path(FIELD_PROPERTIES).path("mapbox_id").asText(null)));
    }

    /** Dirección completa; si Mapbox no la da, nombre + lugar. */
    private static String textoDe(JsonNode feature) {
        JsonNode propiedades = feature.path(FIELD_PROPERTIES);
        String completa = propiedades.path("full_address").asText("");
        if (!completa.isBlank()) {
            return completa;
        }
        String nombre = propiedades.path("name").asText("");
        String lugar = propiedades.path("place_formatted").asText("");
        return lugar.isBlank() ? nombre : nombre + ", " + lugar;
    }

    private static String textoDistancia(double km) {
        return String.format(ES_CO, "%.1f km", km);
    }

    private static String textoDuracion(double minutos) {
        long total = Math.round(minutos);
        return total < 60 ? total + " min" : (total / 60) + " h " + (total % 60) + " min";
    }

    /**
     * GET con manejo de errores sin filtrar la URL (lleva el token). Un 422 (consulta
     * vacía o demasiado larga) se devuelve como respuesta vacía: "sin resultados".
     */
    private JsonNode get(String url) {
        try {
            JsonNode cuerpo = rest.get().uri(url).retrieve().body(JsonNode.class);
            if (cuerpo == null) {
                throw new IllegalStateException("Mapbox devolvió una respuesta vacía");
            }
            return cuerpo;
        } catch (RestClientResponseException ex) {
            int estado = ex.getStatusCode().value();
            if (estado == 422) {
                return tools.jackson.databind.node.JsonNodeFactory.instance.objectNode();
            }
            if (estado == 401 || estado == 403) {
                throw new IllegalStateException(
                        "Mapbox rechazó la petición (HTTP " + estado + "): revisa el token y sus permisos.");
            }
            if (estado == 429) {
                throw new IllegalStateException("Cuota de Mapbox excedida (HTTP 429).");
            }
            throw new IllegalStateException("Mapbox falló (HTTP " + estado + ").");
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // Sin el mensaje: puede contener la URL con el token.
            throw new IllegalStateException("No se pudo contactar Mapbox (" + ex.getClass().getSimpleName() + ").");
        }
    }
}
