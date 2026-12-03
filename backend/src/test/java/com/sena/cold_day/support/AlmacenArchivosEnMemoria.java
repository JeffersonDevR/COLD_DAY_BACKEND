package com.sena.cold_day.support;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.shared.domain.AlmacenArchivos;
import com.sena.cold_day.core.shared.domain.AlmacenFallidoException;
import com.sena.cold_day.core.shared.domain.AlmacenNoConfiguradoException;

/**
 * Almacen en memoria para las pruebas: nunca toca la red. {@code disponible(false)}
 * simula un bucket sin configurar. Llama a {@code reiniciar()} en el cleanup de cada test.
 */
@Component
@Primary
public class AlmacenArchivosEnMemoria implements AlmacenArchivos {

    private final Map<String, byte[]> objetos = new ConcurrentHashMap<>();
    private volatile boolean disponible = true;
    private volatile boolean fallando = false;

    @Override
    public void guardar(String clave, byte[] contenido, String tipoContenido) {
        exigirDisponible();
        objetos.put(clave, contenido);
    }

    @Override
    public byte[] leer(String clave) {
        exigirDisponible();
        byte[] contenido = objetos.get(clave);
        if (contenido == null) {
            throw new com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException("No encontramos el archivo");
        }
        return contenido;
    }

    @Override
    public URI enlaceTemporal(String clave, String tipoContenido, Duration vigencia) {
        exigirDisponible();
        return URI.create("https://bucket.test/" + clave + "?X-Amz-Expires=" + vigencia.toSeconds());
    }

    public Map<String, byte[]> objetos() {
        return objetos;
    }

    public void disponible(boolean valor) {
        this.disponible = valor;
    }

    /** Simula un bucket que responde con error (el detalle del SDK no debe llegar al cliente). */
    public void fallando(boolean valor) {
        this.fallando = valor;
    }

    public void reiniciar() {
        objetos.clear();
        disponible = true;
        fallando = false;
    }

    private void exigirDisponible() {
        if (!disponible) {
            throw new AlmacenNoConfiguradoException();
        }
        if (fallando) {
            throw new AlmacenFallidoException(new RuntimeException("detalle-sdk"));
        }
    }
}
