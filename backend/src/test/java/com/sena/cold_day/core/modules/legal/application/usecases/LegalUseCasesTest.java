package com.sena.cold_day.core.modules.legal.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sena.cold_day.core.modules.legal.application.dto.ConsentimientoItemCommand;
import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;
import com.sena.cold_day.core.modules.legal.domain.exception.ConsentimientoDesactualizadoException;
import com.sena.cold_day.core.modules.legal.domain.exception.DocumentoLegalNoEncontradoException;
import com.sena.cold_day.core.modules.legal.domain.exception.RolLegalInvalidoException;
import com.sena.cold_day.core.modules.legal.domain.repository.ConsentimientoUsuarioRepository;
import com.sena.cold_day.core.modules.legal.domain.repository.DocumentoLegalRepository;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@ExtendWith(MockitoExtension.class)
class LegalUseCasesTest {

    private static final Instant AHORA = Instant.parse("2026-12-15T15:00:00Z");
    private static final UsuarioId USUARIO_ID = new UsuarioId(10L);

    @Mock
    private DocumentoLegalRepository documentoRepo;
    @Mock
    private ConsentimientoUsuarioRepository consentimientoRepo;

    private ObtenerDocumentosVigentesUseCase obtenerUseCase;
    private RegistrarConsentimientoUseCase registrarUseCase;
    private VerificarConsentimientoVigenteUseCase verificarUseCase;

    @BeforeEach
    void setUp() {
        obtenerUseCase = new ObtenerDocumentosVigentesUseCase(documentoRepo);
        registrarUseCase = new RegistrarConsentimientoUseCase(
                documentoRepo, consentimientoRepo, Clock.fixed(AHORA, ZoneOffset.UTC));
        verificarUseCase = new VerificarConsentimientoVigenteUseCase(documentoRepo, consentimientoRepo);
    }

    @Test
    void obtenerPorRolRechazaRolAdministrativo() {
        assertThatThrownBy(() -> obtenerUseCase.obtenerPorRol(Rol.ADMINISTRADOR))
                .isInstanceOf(RolLegalInvalidoException.class);
    }

    @Test
    void obtenerPorRolConsultaSoloTiposDelRol() {
        DocumentoLegal terminos = doc(TipoDocumentoLegal.TERMINOS_CONDICIONES, true);
        when(documentoRepo.buscarActivosPorTipos(anySet())).thenReturn(List.of(terminos));

        List<DocumentoLegal> resultado = obtenerUseCase.obtenerPorRol(Rol.CLIENTE);

        assertThat(resultado).containsExactly(terminos);
    }

    @Test
    void registrarConsentimientoGuardaRegistroInmutableConMetadatos() {
        DocumentoLegal terminos = doc(TipoDocumentoLegal.TERMINOS_CONDICIONES, true);
        when(documentoRepo.buscarPorIds(Set.of(terminos.getId()))).thenReturn(List.of(terminos));
        when(consentimientoRepo.guardar(any())).thenAnswer(inv -> inv.getArgument(0));

        List<ConsentimientoUsuario> guardados = registrarUseCase.registrar(
                USUARIO_ID,
                Rol.CLIENTE,
                List.of(new ConsentimientoItemCommand(terminos.getId(), true)),
                "190.10.20.30",
                "ColdDayMobile/1.0",
                "dev-123");

        assertThat(guardados).hasSize(1);
        ConsentimientoUsuario c = guardados.getFirst();
        assertThat(c.getUsuarioId()).isEqualTo(10L);
        assertThat(c.getDocumentoLegalId()).isEqualTo(terminos.getId());
        assertThat(c.getVersionAceptada()).isEqualTo("1.0.0");
        assertThat(c.isAceptado()).isTrue();
        assertThat(c.getIpOrigen()).isEqualTo("190.10.20.30");
        assertThat(c.getUserAgent()).isEqualTo("ColdDayMobile/1.0");
        assertThat(c.getDispositivoId()).isEqualTo("dev-123");
        assertThat(c.getFechaHoraUtc()).isEqualTo(AHORA);
        verify(consentimientoRepo).guardar(any());
    }

    @Test
    void registrarConsentimientoRechazaRevocarDocumentoObligatorio() {
        DocumentoLegal privacidad = doc(TipoDocumentoLegal.POLITICA_PRIVACIDAD, true);
        when(documentoRepo.buscarPorIds(Set.of(privacidad.getId()))).thenReturn(List.of(privacidad));

        assertThatThrownBy(() -> registrarUseCase.registrar(
                USUARIO_ID,
                Rol.CLIENTE,
                List.of(new ConsentimientoItemCommand(privacidad.getId(), false)),
                "127.0.0.1",
                "JUnit",
                null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void registrarConsentimientoPermiteRevocarDocumentoOpcional() {
        DocumentoLegal marketing = doc(TipoDocumentoLegal.COMUNICACIONES_COMERCIALES, false);
        when(documentoRepo.buscarPorIds(Set.of(marketing.getId()))).thenReturn(List.of(marketing));
        when(consentimientoRepo.guardar(any())).thenAnswer(inv -> inv.getArgument(0));

        List<ConsentimientoUsuario> guardados = registrarUseCase.registrar(
                USUARIO_ID,
                Rol.CLIENTE,
                List.of(new ConsentimientoItemCommand(marketing.getId(), false)),
                "127.0.0.1",
                "JUnit",
                null);

        assertThat(guardados).hasSize(1);
        assertThat(guardados.getFirst().isAceptado()).isFalse();
    }

    @Test
    void registrarConsentimientoRechazaDocumentoInactivo() {
        DocumentoLegal inactivo = DocumentoLegal.reconstruir(
                UUID.randomUUID(), TipoDocumentoLegal.TERMINOS_CONDICIONES, "0.9.0",
                "Terminos antiguos", "https://coldday.com.co/legal/v0", "abc", true, AHORA, false);
        when(documentoRepo.buscarPorIds(Set.of(inactivo.getId()))).thenReturn(List.of(inactivo));

        assertThatThrownBy(() -> registrarUseCase.registrar(
                USUARIO_ID,
                Rol.CLIENTE,
                List.of(new ConsentimientoItemCommand(inactivo.getId(), true)),
                "127.0.0.1",
                "JUnit",
                null))
                .isInstanceOf(DocumentoLegalNoEncontradoException.class);
    }

    @Test
    void verificarFallaCuandoFaltaDocumentoObligatorioVigente() {
        DocumentoLegal terminosV2 = doc(TipoDocumentoLegal.TERMINOS_CONDICIONES, true);
        when(documentoRepo.buscarActivosPorTipos(anySet())).thenReturn(List.of(terminosV2));
        when(consentimientoRepo.buscarUltimosPorUsuarioYDocumentos(10L, Set.of(terminosV2.getId())))
                .thenReturn(List.of());

        assertThatThrownBy(() -> verificarUseCase.verificar(USUARIO_ID, Rol.CLIENTE))
                .isInstanceOf(ConsentimientoDesactualizadoException.class);
    }

    @Test
    void verificarPasaCuandoTodosLosObligatoriosEstanAceptados() {
        DocumentoLegal terminos = doc(TipoDocumentoLegal.TERMINOS_CONDICIONES, true);
        DocumentoLegal marketing = doc(TipoDocumentoLegal.COMUNICACIONES_COMERCIALES, false);
        ConsentimientoUsuario aceptado = ConsentimientoUsuario.registrar(
                10L, Rol.CLIENTE, terminos.getId(), terminos.getTipo(), terminos.getVersion(),
                true, AHORA, "127.0.0.1", "JUnit", null);

        when(documentoRepo.buscarActivosPorTipos(anySet())).thenReturn(List.of(terminos, marketing));
        when(consentimientoRepo.buscarUltimosPorUsuarioYDocumentos(10L, Set.of(terminos.getId())))
                .thenReturn(List.of(aceptado));

        verificarUseCase.verificar(USUARIO_ID, Rol.CLIENTE);
        assertThat(verificarUseCase.consultarEstado(USUARIO_ID, Rol.CLIENTE).alDia()).isTrue();
    }

    private static DocumentoLegal doc(TipoDocumentoLegal tipo, boolean obligatorio) {
        return DocumentoLegal.crear(
                tipo,
                "1.0.0",
                "Documento " + tipo.name(),
                "https://coldday.com.co/legal/" + tipo.name().toLowerCase(),
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                obligatorio,
                AHORA);
    }
}
