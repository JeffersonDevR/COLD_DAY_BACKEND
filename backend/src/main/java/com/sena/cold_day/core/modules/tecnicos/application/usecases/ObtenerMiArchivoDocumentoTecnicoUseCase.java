package com.sena.cold_day.core.modules.tecnicos.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;

/** El tecnico abre el archivo de uno de sus propios documentos (enlace temporal de 5 minutos). */
@Service
public class ObtenerMiArchivoDocumentoTecnicoUseCase {

    private final TecnicoRepository tecnicoRepository;
    private final ObtenerArchivoDocumentoTecnicoUseCase obtener;

    public ObtenerMiArchivoDocumentoTecnicoUseCase(TecnicoRepository tecnicoRepository,
            ObtenerArchivoDocumentoTecnicoUseCase obtener) {
        this.tecnicoRepository = tecnicoRepository;
        this.obtener = obtener;
    }

    @Transactional(readOnly = true)
    public EnlaceArchivo obtener(UsuarioId usuarioId, Long documentoId) {
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        // Un documento ajeno, inexistente o sin archivo responde igual: 404, sin revelar si existe.
        return obtener.obtener(tecnico.getId(), documentoId);
    }
}
