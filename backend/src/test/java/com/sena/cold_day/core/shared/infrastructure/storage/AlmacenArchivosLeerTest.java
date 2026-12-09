package com.sena.cold_day.core.shared.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.shared.domain.AlmacenArchivos;
import com.sena.cold_day.core.shared.domain.AlmacenNoConfiguradoException;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.support.AlmacenArchivosEnMemoria;

/** Contrato de {@code AlmacenArchivos.leer}: devuelve lo guardado y distingue «no existe» de «sin bucket». */
class AlmacenArchivosLeerTest {

    @Test
    void leerDevuelveLosMismosBytesGuardados() {
        AlmacenArchivosEnMemoria almacen = new AlmacenArchivosEnMemoria();
        almacen.guardar("comprobantes/1/a.png", new byte[] {1, 2, 3}, "image/png");

        assertThat(almacen.leer("comprobantes/1/a.png")).containsExactly(1, 2, 3);
    }

    @Test
    void leerUnaClaveInexistenteLanzaArchivoNoEncontrado() {
        AlmacenArchivosEnMemoria almacen = new AlmacenArchivosEnMemoria();

        assertThatThrownBy(() -> almacen.leer("no/existe.png")).isInstanceOf(ArchivoNoEncontradoException.class);
    }

    @Test
    void sinBucketConfiguradoLeerLanzaNoConfigurado() {
        AlmacenArchivos almacen = new AlmacenArchivosConfig()
                .almacenArchivos(new AlmacenArchivosProperties("", "", "", "", ""));

        assertThatThrownBy(() -> almacen.leer("a/b.pdf")).isInstanceOf(AlmacenNoConfiguradoException.class);
    }
}
