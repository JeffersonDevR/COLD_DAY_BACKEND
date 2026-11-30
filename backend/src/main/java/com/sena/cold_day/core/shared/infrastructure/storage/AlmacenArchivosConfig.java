package com.sena.cold_day.core.shared.infrastructure.storage;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.sena.cold_day.core.shared.domain.AlmacenArchivos;
import com.sena.cold_day.core.shared.domain.AlmacenNoConfiguradoException;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

@Configuration
@EnableConfigurationProperties(AlmacenArchivosProperties.class)
public class AlmacenArchivosConfig {

    @Bean
    public AlmacenArchivos almacenArchivos(AlmacenArchivosProperties propiedades) {
        if (propiedades.configurado()) {
            return new S3AlmacenArchivos(propiedades);
        }
        return new AlmacenArchivos() {
            @Override
            public void guardar(String clave, byte[] contenido, String tipoContenido) {
                throw new AlmacenNoConfiguradoException();
            }

            @Override
            public URI enlaceTemporal(String clave, Duration vigencia) {
                throw new AlmacenNoConfiguradoException();
            }
        };
    }

    @Bean
    public GestorArchivos gestorArchivos(AlmacenArchivos almacen, Clock clock) {
        return new GestorArchivos(almacen, clock);
    }
}
