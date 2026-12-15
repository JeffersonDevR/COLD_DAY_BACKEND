package com.sena.cold_day.core.modules.legal.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "documento_legal")
public class DocumentoLegalJpaEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 64)
    private TipoDocumentoLegal tipo;

    @Column(nullable = false, length = 32)
    private String version;

    @Column(nullable = false, length = 255)
    private String titulo;

    @Column(name = "url_publica", nullable = false, columnDefinition = "text")
    private String urlPublica;

    @Column(name = "contenido_hash_sha256", nullable = false, length = 64)
    private String contenidoHashSha256;

    @Column(nullable = false)
    private boolean obligatorio;

    @Column(name = "vigente_desde", nullable = false)
    private Instant vigenteDesde;

    @Column(nullable = false)
    private boolean activo;

    protected DocumentoLegalJpaEntity() {
    }

    public static DocumentoLegalJpaEntity fromDomain(DocumentoLegal domain) {
        DocumentoLegalJpaEntity entity = new DocumentoLegalJpaEntity();
        entity.id = domain.getId();
        entity.tipo = domain.getTipo();
        entity.version = domain.getVersion();
        entity.titulo = domain.getTitulo();
        entity.urlPublica = domain.getUrlPublica();
        entity.contenidoHashSha256 = domain.getContenidoHashSha256();
        entity.obligatorio = domain.isObligatorio();
        entity.vigenteDesde = domain.getVigenteDesde();
        entity.activo = domain.isActivo();
        return entity;
    }

    public DocumentoLegal toDomain() {
        return DocumentoLegal.reconstruir(id, tipo, version, titulo, urlPublica,
                contenidoHashSha256, obligatorio, vigenteDesde, activo);
    }
}
