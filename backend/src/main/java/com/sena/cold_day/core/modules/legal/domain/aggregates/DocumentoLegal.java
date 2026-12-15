package com.sena.cold_day.core.modules.legal.domain.aggregates;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;

public class DocumentoLegal {

    private final UUID id;
    private final TipoDocumentoLegal tipo;
    private final String version;
    private final String titulo;
    private final String urlPublica;
    private final String contenidoHashSha256;
    private final boolean obligatorio;
    private final Instant vigenteDesde;
    private boolean activo;

    private DocumentoLegal(UUID id, TipoDocumentoLegal tipo, String version, String titulo,
            String urlPublica, String contenidoHashSha256, boolean obligatorio,
            Instant vigenteDesde, boolean activo) {
        this.id = Objects.requireNonNull(id, "id es obligatorio");
        this.tipo = Objects.requireNonNull(tipo, "tipo es obligatorio");
        this.version = exigirTexto(version, "version");
        this.titulo = exigirTexto(titulo, "titulo");
        this.urlPublica = exigirTexto(urlPublica, "urlPublica");
        this.contenidoHashSha256 = exigirTexto(contenidoHashSha256, "contenidoHashSha256");
        this.obligatorio = obligatorio;
        this.vigenteDesde = Objects.requireNonNull(vigenteDesde, "vigenteDesde es obligatorio");
        this.activo = activo;
    }

    public static DocumentoLegal crear(TipoDocumentoLegal tipo, String version, String titulo,
            String urlPublica, String contenidoHashSha256, boolean obligatorio, Instant vigenteDesde) {
        return new DocumentoLegal(UUID.randomUUID(), tipo, version, titulo, urlPublica,
                contenidoHashSha256, obligatorio, vigenteDesde, true);
    }

    public static DocumentoLegal reconstruir(UUID id, TipoDocumentoLegal tipo, String version, String titulo,
            String urlPublica, String contenidoHashSha256, boolean obligatorio,
            Instant vigenteDesde, boolean activo) {
        return new DocumentoLegal(id, tipo, version, titulo, urlPublica,
                contenidoHashSha256, obligatorio, vigenteDesde, activo);
    }

    private static String exigirTexto(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " no puede ser vacio");
        }
        return valor.trim();
    }

    public UUID getId() {
        return id;
    }

    public TipoDocumentoLegal getTipo() {
        return tipo;
    }

    public String getVersion() {
        return version;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getUrlPublica() {
        return urlPublica;
    }

    public String getContenidoHashSha256() {
        return contenidoHashSha256;
    }

    public boolean isObligatorio() {
        return obligatorio;
    }

    public Instant getVigenteDesde() {
        return vigenteDesde;
    }

    public boolean isActivo() {
        return activo;
    }

    public void desactivar() {
        this.activo = false;
    }
}
