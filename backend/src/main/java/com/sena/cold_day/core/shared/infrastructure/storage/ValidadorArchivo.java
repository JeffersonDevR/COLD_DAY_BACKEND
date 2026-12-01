package com.sena.cold_day.core.shared.infrastructure.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.sena.cold_day.core.shared.domain.ArchivoInvalidoException;
import com.sena.cold_day.core.shared.domain.ArchivoValidado;

/**
 * Valida JPG/PNG/PDF de hasta 10 MB por su contenido (no la extension ni el Content-Type):
 * la imagen debe decodificarse y el PDF debe estar completo.
 */
@Component
public class ValidadorArchivo {

    static final int MAXIMO_BYTES = 10 * 1024 * 1024;
    static final long MAXIMO_PIXELES = 40_000_000L;

    public ArchivoValidado validar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ArchivoInvalidoException("El archivo esta vacio");
        }
        if (archivo.getSize() > MAXIMO_BYTES) {
            throw new ArchivoInvalidoException("El archivo supera 10 MB");
        }
        byte[] bytes;
        try {
            bytes = archivo.getBytes();
        } catch (IOException e) {
            throw new ArchivoInvalidoException("No pudimos leer el archivo");
        }
        if (bytes.length == 0) {
            throw new ArchivoInvalidoException("El archivo esta vacio");
        }
        if (bytes.length > MAXIMO_BYTES) {
            throw new ArchivoInvalidoException("El archivo supera 10 MB");
        }
        if (empiezaCon(bytes, 0xFF, 0xD8, 0xFF)) {
            exigirImagenLegible(bytes);
            return new ArchivoValidado(bytes, "image/jpeg", "jpg");
        }
        if (empiezaCon(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            exigirImagenLegible(bytes);
            return new ArchivoValidado(bytes, "image/png", "png");
        }
        if (empiezaCon(bytes, '%', 'P', 'D', 'F', '-')) {
            exigirPdfCompleto(bytes);
            return new ArchivoValidado(bytes, "application/pdf", "pdf");
        }
        throw new ArchivoInvalidoException("Solo se aceptan archivos JPG, PNG o PDF");
    }

    /** Mira las dimensiones antes de decodificar, para no abrir imagenes enormes. */
    private static void exigirImagenLegible(byte[] bytes) {
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                throw new ArchivoInvalidoException("La imagen esta danada");
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(entrada);
                if ((long) lector.getWidth(0) * lector.getHeight(0) > MAXIMO_PIXELES) {
                    throw new ArchivoInvalidoException("La imagen es demasiado grande");
                }
                // Submuestreo: recorre todo el archivo sin reservar la imagen completa.
                ImageReadParam parametros = lector.getDefaultReadParam();
                parametros.setSourceSubsampling(8, 8, 0, 0);
                lector.read(0, parametros);
            } finally {
                lector.dispose();
            }
        } catch (ArchivoInvalidoException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new ArchivoInvalidoException("La imagen esta danada");
        }
    }

    private static void exigirPdfCompleto(byte[] bytes) {
        int desde = Math.max(0, bytes.length - 1024);
        String cola = new String(bytes, desde, bytes.length - desde, StandardCharsets.ISO_8859_1);
        if (!cola.contains("%%EOF")) {
            throw new ArchivoInvalidoException("El PDF esta incompleto");
        }
    }

    private static boolean empiezaCon(byte[] bytes, int... firma) {
        if (bytes.length < firma.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if ((bytes[i] & 0xFF) != firma[i]) {
                return false;
            }
        }
        return true;
    }
}
