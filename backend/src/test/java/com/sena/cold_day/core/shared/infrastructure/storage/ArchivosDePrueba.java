package com.sena.cold_day.core.shared.infrastructure.storage;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import javax.imageio.ImageIO;

/** Archivos minimos pero completos, de los que el validador si acepta. */
public final class ArchivosDePrueba {

    private ArchivosDePrueba() {
    }

    public static byte[] jpg() {
        return imagen("jpg", 4, 4);
    }

    public static byte[] png() {
        return imagen("png", 4, 4);
    }

    public static byte[] pdf() {
        return "%PDF-1.7\ncontenido\n%%EOF\n".getBytes();
    }

    public static byte[] imagen(String formato, int ancho, int alto) {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB), formato, salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
