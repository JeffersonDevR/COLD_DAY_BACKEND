package com.sena.cold_day.core.shared.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.sena.cold_day.core.modules.proveedores.domain.entities.DocumentoProveedor;
import com.sena.cold_day.core.modules.proveedores.domain.repository.DocumentoProveedorRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.ProveedorId;
import com.sena.cold_day.core.modules.proveedores.infrastructure.repository.DocumentoProveedorRepositoryAdapter;
import com.sena.cold_day.core.modules.tecnicos.domain.entities.DocumentoTecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.DocumentoTecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.tecnicos.infrastructure.repository.DocumentoTecnicoRepositoryAdapter;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;
import com.sena.cold_day.support.FkFixtures;

@DataJpaTest
@Import({ DocumentoTecnicoRepositoryAdapter.class, DocumentoProveedorRepositoryAdapter.class })
class ArchivoAdjuntoPersistenciaIT {

    private static final Instant AHORA = Instant.parse("2026-11-28T10:00:00Z");

    @Autowired JdbcTemplate jdbc;
    @Autowired DocumentoTecnicoRepository documentosTecnico;
    @Autowired DocumentoProveedorRepository documentosProveedor;
    FkFixtures fx;

    @BeforeEach
    void fixtures() {
        fx = new FkFixtures(jdbc);
    }

    @Test
    void documentoTecnicoConservaClaveTipoYFecha() {
        TecnicoId tecnico = TecnicoId.desde(fx.tecnico(UUID.randomUUID()));
        DocumentoTecnico doc = new DocumentoTecnico(null, tecnico, "CEDULA", LocalDate.of(2024, 1, 1), null);
        assertThat(doc.tieneArchivo()).isFalse();

        doc.adjuntar(new ArchivoAdjunto("documentos/tecnicos/x/a.pdf", "application/pdf", AHORA));
        DocumentoTecnico guardado = documentosTecnico.save(doc);

        DocumentoTecnico leido = documentosTecnico.buscarPorId(guardado.getId()).orElseThrow();
        assertThat(leido.tieneArchivo()).isTrue();
        assertThat(leido.getArchivo()).isEqualTo(doc.getArchivo());
    }

    @Test
    void documentoProveedorConservaClaveTipoYFecha() {
        ProveedorId proveedor = ProveedorId.desde(fx.proveedor(UUID.randomUUID()));
        DocumentoProveedor doc = new DocumentoProveedor(null, proveedor, "RUT", null);
        assertThat(doc.tieneArchivo()).isFalse();

        DocumentoProveedor guardado = documentosProveedor.save(
                doc.conArchivo(new ArchivoAdjunto("documentos/proveedores/x/a.png", "image/png", AHORA)));

        DocumentoProveedor leido = documentosProveedor.buscarPorProveedor(proveedor).get(0);
        assertThat(leido.tieneArchivo()).isTrue();
        assertThat(leido.archivo()).isEqualTo(guardado.archivo());
    }

    @Test
    void filasAntiguasSinColumnasSeLeenSinArchivo() {
        TecnicoId tecnico = TecnicoId.desde(fx.tecnico(UUID.randomUUID()));
        DocumentoTecnico guardado = documentosTecnico.save(
                new DocumentoTecnico(null, tecnico, "RUT", LocalDate.of(2024, 1, 1), null));

        assertThat(documentosTecnico.buscarPorId(guardado.getId()).orElseThrow().tieneArchivo()).isFalse();
    }
}
