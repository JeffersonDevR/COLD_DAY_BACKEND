package com.sena.cold_day.core.modules.maps.infrastructure.mapbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.sena.cold_day.core.modules.maps.infrastructure.config.MapsProperties;

class MapboxMapsAdapterTest {

    private static final String TOKEN = "pk.secreto-de-prueba";
    private static final MapsProperties PROPS = new MapsProperties(TOKEN, true, "es", "CO", 4000, 60, 200, false);

    private static final String DIRECCION = """
            {"type":"FeatureCollection","features":[{"type":"Feature",
            "geometry":{"type":"Point","coordinates":[-72.5,7.8]},
            "properties":{"mapbox_id":"mid","name":"Calle 1","full_address":"Calle 1, Cúcuta, Colombia"}}]}
            """;

    private MockRestServiceServer server;
    private MapboxMapsAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        adapter = new MapboxMapsAdapter(PROPS, builder.build());
    }

    @Test
    void geocodificarLeeLaPrimeraDireccionYLaLongitudVieneAntesQueLaLatitud() {
        server.expect(requestTo(Matchers.allOf(Matchers.containsString("/search/geocode/v6/forward"),
                Matchers.containsString("country=co"), Matchers.containsString("limit=1"),
                Matchers.not(Matchers.containsString("permanent")))))
                .andRespond(withSuccess(DIRECCION, MediaType.APPLICATION_JSON));

        var resultado = adapter.geocodificar("Calle 1");

        assertThat(resultado).hasValueSatisfying(d -> {
            assertThat(d.direccionFormateada()).isEqualTo("Calle 1, Cúcuta, Colombia");
            assertThat(d.latitud()).isEqualTo(7.8);
            assertThat(d.longitud()).isEqualTo(-72.5);
            assertThat(d.placeId()).isEqualTo("mid");
        });
        server.verify();
    }

    @Test
    void sinResultadosDevuelveVacio() {
        server.expect(requestTo(Matchers.containsString("/forward")))
                .andRespond(withSuccess("{\"features\":[]}", MediaType.APPLICATION_JSON));

        assertThat(adapter.geocodificar("Nada")).isEmpty();
    }

    @Test
    void unaConsultaRechazadaPor422EsSinResultados() {
        server.expect(requestTo(Matchers.containsString("/forward"))).andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY));

        assertThat(adapter.geocodificar("x".repeat(500))).isEmpty();
    }

    @Test
    void laInversaPideLongitudYLatitudYNoEsPermanenteSalvoQueSeConfigure() {
        server.expect(requestTo(Matchers.allOf(Matchers.containsString("/reverse"),
                Matchers.containsString("longitude=-72.500000"), Matchers.containsString("latitude=7.800000"))))
                .andRespond(withSuccess(DIRECCION, MediaType.APPLICATION_JSON));

        assertThat(adapter.inversa(7.8, -72.5)).isPresent();
    }

    @Test
    void conGeocodificacionPermanentePideElModoPermanente() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer otro = MockRestServiceServer.bindTo(builder).build();
        var permanente = new MapboxMapsAdapter(
                new MapsProperties(TOKEN, true, "es", "CO", 4000, 60, 200, true), builder.build());
        otro.expect(requestTo(Matchers.containsString("permanent=true")))
                .andRespond(withSuccess(DIRECCION, MediaType.APPLICATION_JSON));

        permanente.geocodificar("Calle 1");

        otro.verify();
    }

    @Test
    void autocompletarUsaElSesgoComoProximidadConLongitudPrimero() {
        server.expect(requestTo(Matchers.allOf(Matchers.containsString("autocomplete=true"),
                Matchers.containsString("proximity=-72.500000,7.800000"), Matchers.containsString("limit=5"),
                Matchers.not(Matchers.containsString("permanent")))))
                .andRespond(withSuccess(DIRECCION, MediaType.APPLICATION_JSON));

        var sugerencias = adapter.autocompletar("Calle", 7.8, -72.5);

        assertThat(sugerencias).singleElement().satisfies(s -> {
            assertThat(s.descripcion()).isEqualTo("Calle 1, Cúcuta, Colombia");
            assertThat(s.placeId()).isEqualTo("mid");
        });
    }

    @Test
    void rutaLeeDistanciaDuracionYGeometria() {
        server.expect(requestTo(Matchers.allOf(Matchers.containsString("/directions/v5/mapbox/driving/-72.500000,7.800000;-72.400000,7.900000"),
                Matchers.containsString("geometries=polyline"), Matchers.containsString("overview=full"))))
                .andRespond(withSuccess("""
                        {"code":"Ok","routes":[{"distance":3200.0,"duration":600.0,"geometry":"_p~iF~ps|U"}]}
                        """, MediaType.APPLICATION_JSON));

        var ruta = adapter.ruta(7.8, -72.5, 7.9, -72.4);

        assertThat(ruta).hasValueSatisfying(r -> {
            assertThat(r.distanciaKm()).isEqualTo(3.2);
            assertThat(r.duracionMin()).isEqualTo(10.0);
            assertThat(r.polyline()).isEqualTo("_p~iF~ps|U");
        });
    }

    @Test
    void laDistanciaNoPideGeometriaYTraeTextoEnEspanol() {
        server.expect(requestTo(Matchers.containsString("overview=false")))
                .andRespond(withSuccess("""
                        {"code":"Ok","routes":[{"distance":3200.0,"duration":4500.0,"geometry":""}]}
                        """, MediaType.APPLICATION_JSON));

        var distancia = adapter.distancia(7.8, -72.5, 7.9, -72.4);

        assertThat(distancia).hasValueSatisfying(d -> {
            assertThat(d.distanciaTexto()).isEqualTo("3,2 km");
            assertThat(d.duracionTexto()).isEqualTo("1 h 15 min");
        });
    }

    @Test
    void sinRutaConduciblePorCodigoDevuelveVacio() {
        server.expect(requestTo(Matchers.containsString("/directions/")))
                .andRespond(withSuccess("{\"code\":\"NoRoute\",\"routes\":[]}", MediaType.APPLICATION_JSON));

        assertThat(adapter.ruta(7.8, -72.5, 7.9, -72.4)).isEmpty();
    }

    @Test
    void unFalloNuncaFiltraElTokenNiLaUrl() {
        server.expect(requestTo(Matchers.containsString("/forward"))).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> adapter.geocodificar("Calle 1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageNotContaining(TOKEN)
                .hasMessageNotContaining("api.mapbox.com");
    }

    @Test
    void unaCaidaDeRedNoFiltraElTokenNiLaUrl() {
        server.expect(requestTo(Matchers.containsString("/directions/")))
                .andRespond(request -> {
                    throw new java.io.IOException("connect failed: https://api.mapbox.com/?access_token=" + TOKEN);
                });

        assertThatThrownBy(() -> adapter.ruta(7.8, -72.5, 7.9, -72.4))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void unCodigoDeDirectionsInesperadoEsError() {
        server.expect(requestTo(Matchers.containsString("/directions/")))
                .andRespond(withSuccess("{\"code\":\"InvalidInput\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adapter.ruta(7.8, -72.5, 7.9, -72.4)).isInstanceOf(IllegalStateException.class);
    }
}
