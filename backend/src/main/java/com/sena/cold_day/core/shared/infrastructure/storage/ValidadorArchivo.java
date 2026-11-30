package com.sena.cold_day.core.shared.infrastructure.storage;

import java.io.IOException;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.sena.cold_day.core.shared.domain.ArchivoInvalidoException;
import com.sena.cold_day.core.shared.domain.ArchivoValidado;

/** Valida JPG/PNG/PDF de hasta 10 MB mirando los primeros bytes (no la extension ni el Content-Type). */
@Component
public class ValidadorArchivo {

    static final int MAXIMO_BYTES = 10 * 1024 * 1024;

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
            return new ArchivoValidado(bytes, "image/jpeg", "jpg");
        }
        if (empiezaCon(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return new ArchivoValidado(bytes, "image/png", "png");
        }
        if (empiezaCon(bytes, '%', 'P', 'D', 'F', '-')) {
            return new ArchivoValidado(bytes, "application/pdf", "pdf");
        }
        throw new ArchivoInvalidoException("Solo se aceptan archivos JPG, PNG o PDF");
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
