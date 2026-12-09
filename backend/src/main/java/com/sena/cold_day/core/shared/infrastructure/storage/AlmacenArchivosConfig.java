package com.sena.cold_day.core.shared.infrastructure.storage;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.sena.cold_day.core.shared.domain.AlmacenArchivos;
import com.sena.cold_day.core.shared.domain.AlmacenNoConfiguradoException;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

@Configuration
@EnableConfigurationProperties(AlmacenArchivosProperties.class)
public class AlmacenArchivosConfig {

    private static final Logger log = LoggerFactory.getLogger(AlmacenArchivosConfig.class);

    @Bean
    public AlmacenArchivos almacenArchivos(AlmacenArchivosProperties propiedades) {
        if (!propiedades.configurado()) {
            return noConfigurado();
        }
        if (!endpointValido(propiedades.endpoint())) {
            // Mal escrito (p. ej. sin https://): la app arranca y las rutas de archivo responden 503.
            log.error("STORAGE_ENDPOINT no es una URL http(s) valida: el almacenamiento queda desactivado");
            return noConfigurado();
        }
        try {
            return new S3AlmacenArchivos(propiedades);
        } catch (RuntimeException e) {
            log.error("No se pudo construir el cliente del bucket: el almacenamiento queda desactivado", e);
            return noConfigurado();
        }
    }

    private static boolean endpointValido(String endpoint) {
        try {
            URI uri = URI.create(endpoint.trim());
            return ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static AlmacenArchivos noConfigurado() {
        return new AlmacenArchivos() {
            @Override
            public void guardar(String clave, byte[] contenido, String tipoContenido) {
                throw new AlmacenNoConfiguradoException();
            }

            @Override
            public byte[] leer(String clave) {
                throw new AlmacenNoConfiguradoException();
            }

            @Override
            public URI enlaceTemporal(String clave, String tipoContenido, Duration vigencia) {
                throw new AlmacenNoConfiguradoException();
            }
        };
    }

    @Bean
    public GestorArchivos gestorArchivos(AlmacenArchivos almacen, Clock clock) {
        return new GestorArchivos(almacen, clock);
    }
}
