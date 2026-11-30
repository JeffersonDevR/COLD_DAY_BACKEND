package com.sena.cold_day.core.modules.tecnicos.infrastructure.persistence;

import com.sena.cold_day.core.modules.tecnicos.domain.entities.DocumentoTecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "documento_tecnico", indexes = {
        @Index(name = "idx_documento_tecnico_tecnico_id", columnList = "tecnico_id")
})
@Getter
@Setter
@NoArgsConstructor
public class DocumentoTecnicoJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tecnico_id", nullable = false)
    private UUID tecnicoId;

    @Column(nullable = false)
    private String tipo;

    @Column(name = "fecha_expedicion")
    private java.time.LocalDate fechaExpedicion;

    @Column(name = "fecha_vencimiento")
    private java.time.LocalDate fechaVencimiento;

    @Column(name = "archivo_clave", length = 300)
    private String archivoClave;

    @Column(name = "archivo_tipo", length = 50)
    private String archivoTipo;

    @Column(name = "archivo_cargado_en")
    private java.time.Instant archivoCargadoEn;

    public static DocumentoTecnicoJpaEntity fromDomain(DocumentoTecnico documento) {
        DocumentoTecnicoJpaEntity target = new DocumentoTecnicoJpaEntity();
        target.id = documento.getId();
        target.tecnicoId = documento.getTecnicoId().valor();
        target.tipo = documento.getTipo();
        target.fechaExpedicion = documento.getFechaExpedicion();
        target.fechaVencimiento = documento.getFechaVencimiento();
        if (documento.getArchivo() != null) {
            target.archivoClave = documento.getArchivo().clave();
            target.archivoTipo = documento.getArchivo().tipoContenido();
            target.archivoCargadoEn = documento.getArchivo().cargadoEn();
        }
        return target;
    }

    public DocumentoTecnico toDomain() {
        ArchivoAdjunto archivo = archivoClave == null ? null
                : new ArchivoAdjunto(archivoClave, archivoTipo, archivoCargadoEn);
        return new DocumentoTecnico(id, TecnicoId.desde(tecnicoId), tipo, fechaExpedicion, fechaVencimiento, archivo);
    }
}
