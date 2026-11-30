package com.sena.cold_day.core.shared.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.shared.domain.AlmacenArchivos;
import com.sena.cold_day.core.shared.domain.AlmacenNoConfiguradoException;

class AlmacenArchivosConfigTest {

    private final AlmacenArchivosConfig config = new AlmacenArchivosConfig();

    @Test
    void sinVariablesElBeanLanzaNoConfigurado() {
        AlmacenArchivos almacen = config.almacenArchivos(new AlmacenArchivosProperties("", "", "", "", ""));

        assertThatThrownBy(() -> almacen.guardar("a/b.pdf", new byte[] {1}, "application/pdf"))
                .isInstanceOf(AlmacenNoConfiguradoException.class);
        assertThatThrownBy(() -> almacen.enlaceTemporal("a/b.pdf", Duration.ofMinutes(5)))
                .isInstanceOf(AlmacenNoConfiguradoException.class);
    }

    @Test
    void conVariablesSeConstruyeElClienteS3() {
        AlmacenArchivos almacen = config.almacenArchivos(new AlmacenArchivosProperties(
                "https://storage.example.test", "auto", "mi-bucket", "AKIATEST", "secret-test"));

        assertThat(almacen).isInstanceOf(S3AlmacenArchivos.class);
        String url = almacen.enlaceTemporal("a/b.pdf", Duration.ofMinutes(5)).toString();
        assertThat(url).startsWith("https://mi-bucket.storage.example.test/");
        assertThat(url).contains("X-Amz-Expires=300");
    }
}
