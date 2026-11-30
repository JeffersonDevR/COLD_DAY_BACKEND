package com.sena.cold_day.core.modules.proveedores.domain.entities;

import java.time.LocalDate;

import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.ProveedorId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;

public record DocumentoProveedor(Long id, ProveedorId proveedorId, String tipo, LocalDate fechaVencimiento,
        ArchivoAdjunto archivo) {

    public DocumentoProveedor(Long id, ProveedorId proveedorId, String tipo, LocalDate fechaVencimiento) {
        this(id, proveedorId, tipo, fechaVencimiento, null);
    }

    public boolean tieneArchivo() {
        return archivo != null;
    }

    public DocumentoProveedor conArchivo(ArchivoAdjunto nuevo) {
        return new DocumentoProveedor(id, proveedorId, tipo, fechaVencimiento, nuevo);
    }


    public DocumentoProveedor {
        if (tipo == null || tipo.isBlank()) {
            throw new IllegalArgumentException("El tipo de documento es requerido");
        }
    }

    public boolean estaVigente(LocalDate hoy) {
        return fechaVencimiento == null || !fechaVencimiento.isBefore(hoy);
    }
}
