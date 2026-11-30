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
        assertThatThrownBy(() -> almacen.enlaceTemporal("a/b.pdf", "application/pdf", Duration.ofMinutes(5)))
                .isInstanceOf(AlmacenNoConfiguradoException.class);
    }

    @Test
    void conVariablesSeConstruyeElClienteS3() {
        AlmacenArchivos almacen = config.almacenArchivos(new AlmacenArchivosProperties(
                "https://storage.example.test", "auto", "mi-bucket", "AKIATEST", "secret-test"));

        assertThat(almacen).isInstanceOf(S3AlmacenArchivos.class);
        String url = almacen.enlaceTemporal("a/b.pdf", "application/pdf", Duration.ofMinutes(5)).toString();
        assertThat(url).startsWith("https://mi-bucket.storage.example.test/");
        assertThat(url).contains("X-Amz-Expires=300");
    }

    @Test
    void elEnlaceFirmadoFuerzaTipoYDisposicionInline() {
        AlmacenArchivos almacen = config.almacenArchivos(new AlmacenArchivosProperties(
                "https://storage.example.test", "auto", "mi-bucket", "AKIATEST", "secret-test"));

        String url = almacen.enlaceTemporal("a/b.pdf", "application/pdf", Duration.ofMinutes(5)).toString();

        assertThat(url).contains("response-content-type=application%2Fpdf");
        assertThat(url).contains("response-content-disposition=inline");
    }

    @Test
    void endpointMalFormadoDegradaA503EnVezDeTumbarElArranque() {
        for (String endpoint : new String[] { "storage.railway.app", "ftp://storage.example.test", "https://" }) {
            AlmacenArchivos almacen = config.almacenArchivos(new AlmacenArchivosProperties(
                    endpoint, "auto", "mi-bucket", "AKIATEST", "secret-test"));

            assertThatThrownBy(() -> almacen.guardar("a/b.pdf", new byte[] {1}, "application/pdf"))
                    .as(endpoint).isInstanceOf(AlmacenNoConfiguradoException.class);
        }
    }
}
