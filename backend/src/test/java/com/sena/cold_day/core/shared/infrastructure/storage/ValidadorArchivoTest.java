package com.sena.cold_day.core.shared.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.sena.cold_day.core.shared.domain.ArchivoInvalidoException;
import com.sena.cold_day.core.shared.domain.ArchivoValidado;

class ValidadorArchivoTest {

    private static final int DIEZ_MB = 10 * 1024 * 1024;

    private final ValidadorArchivo validador = new ValidadorArchivo();

    private static byte[] con(int tamano, int... inicio) {
        byte[] b = new byte[tamano];
        for (int i = 0; i < inicio.length; i++) {
            b[i] = (byte) inicio[i];
        }
        return b;
    }

    private static MockMultipartFile archivo(String nombre, String tipo, byte[] contenido) {
        return new MockMultipartFile("archivo", nombre, tipo, contenido);
    }

    @Test
    void aceptaJpegPngYPdfPorSuContenido() {
        ArchivoValidado jpg = validador.validar(archivo("a.jpg", "image/jpeg", con(20, 0xFF, 0xD8, 0xFF)));
        ArchivoValidado png = validador.validar(archivo("a.png", "image/png",
                con(20, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)));
        ArchivoValidado pdf = validador.validar(archivo("a.pdf", "application/pdf", "%PDF-1.7 x".getBytes()));

        assertThat(jpg.tipoContenido()).isEqualTo("image/jpeg");
        assertThat(jpg.extension()).isEqualTo("jpg");
        assertThat(png.tipoContenido()).isEqualTo("image/png");
        assertThat(png.extension()).isEqualTo("png");
        assertThat(pdf.tipoContenido()).isEqualTo("application/pdf");
        assertThat(pdf.extension()).isEqualTo("pdf");
    }

    @Test
    void ganaElContenidoSobreElNombreYElTipoDelCliente() {
        ArchivoValidado r = validador.validar(archivo("foto.pdf", "application/pdf",
                con(20, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)));

        assertThat(r.tipoContenido()).isEqualTo("image/png");
        assertThat(r.extension()).isEqualTo("png");
    }

    @Test
    void rechazaArchivoVacioONulo() {
        assertThatThrownBy(() -> validador.validar(archivo("a.pdf", "application/pdf", new byte[0])))
                .isInstanceOf(ArchivoInvalidoException.class).hasMessage("El archivo esta vacio");
        assertThatThrownBy(() -> validador.validar(null))
                .isInstanceOf(ArchivoInvalidoException.class).hasMessage("El archivo esta vacio");
    }

    @Test
    void rechazaMasDeDiezMbPeroAceptaExactamenteDiez() {
        assertThat(validador.validar(archivo("a.pdf", "application/pdf",
                con(DIEZ_MB, '%', 'P', 'D', 'F', '-'))).contenido()).hasSize(DIEZ_MB);
        assertThatThrownBy(() -> validador.validar(archivo("a.pdf", "application/pdf",
                con(DIEZ_MB + 1, '%', 'P', 'D', 'F', '-'))))
                .isInstanceOf(ArchivoInvalidoException.class).hasMessage("El archivo supera 10 MB");
    }

    @Test
    void rechazaUnEjecutableDisfrazadoDePdf() {
        assertThatThrownBy(() -> validador.validar(archivo("a.pdf", "application/pdf", con(50, 'M', 'Z'))))
                .isInstanceOf(ArchivoInvalidoException.class)
                .hasMessage("Solo se aceptan archivos JPG, PNG o PDF");
    }
}
