package com.sena.cold_day.core.modules.ot.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.administracion.infrastructure.persistence.SpringDataLiquidacionRepository;
import com.sena.cold_day.core.modules.clientes.domain.aggregates.Cliente;
import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.ClienteId;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.DireccionPrincipal;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.TipoCliente;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.MotivoCancelacion;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Presupuesto;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaFuente;
import com.sena.cold_day.core.modules.ot.infrastructure.persistence.OtEstadoHistorialJpaEntity;
import com.sena.cold_day.core.modules.ot.infrastructure.persistence.SpringDataOtEstadoHistorialRepository;
import com.sena.cold_day.core.modules.ot.infrastructure.persistence.SpringDataOtRepository;
import com.sena.cold_day.core.modules.proveedores.domain.aggregates.Proveedor;
import com.sena.cold_day.core.modules.proveedores.domain.entities.RequerimientoInsumoItem;
import com.sena.cold_day.core.modules.proveedores.domain.repository.ProveedorRepository;
import com.sena.cold_day.core.modules.proveedores.domain.repository.RequerimientoInsumoRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.EstadoRequerimiento;
import com.sena.cold_day.core.modules.proveedores.infrastructure.persistence.SpringDataOfertaInsumoRepository;
import com.sena.cold_day.core.modules.proveedores.infrastructure.persistence.SpringDataProveedorRepository;
import com.sena.cold_day.core.modules.proveedores.infrastructure.persistence.SpringDataRequerimientoInsumoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.tecnicos.infrastructure.repository.SpringDataTecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.services.PasswordEncoderPort;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.SpringDataUsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.UsuarioJpaEntity;
import com.sena.cold_day.core.shared.domain.Point;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;

/**
 * End-to-end PR7 walk (task 7.8): create/dispatch-assigned OT -> EN_CAMINO ->
 * diagnosis + budget -> approval -> EN_REPARACION -> FINALIZADA, and the
 * rejection/cancellation variants. Every terminal path releases the assigned
 * technician back to DISPONIBLE.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.dispatch.escalamiento-ms=3600000",
        "app.maps.enabled=false",
})
class OtDiagnosticoPresupuestoIT {

    // Inside the metropolitan radius of the configured service center, so the
    // authoritative tariff is the flat base (30,000 COP) for every walk.
    private static final Point UBICACION_SERVICIO = new Point(7.8939, -72.5078);
    private static final String DIAGNOSTICO_PAYLOAD = "{\"fallaDetectada\":\"Compresor averiado\","
            + "\"observaciones\":\"Revisado en sitio\",\"costoManoObra\":120000.00,\"costoRepuestos\":350000.00}";
    private static final String DIAGNOSTICO_CON_INSUMOS_PAYLOAD = "{\"fallaDetectada\":\"Compresor averiado\","
            + "\"observaciones\":\"Revisado en sitio\",\"costoManoObra\":120000.00,\"costoRepuestos\":350000.00,"
            + "\"insumos\":[{\"descripcion\":\"Filtro secadora\",\"cantidad\":2},"
            + "{\"descripcion\":\"Bimetalico universal L55\",\"cantidad\":1}]}";

    @Autowired
    LiquidacionRepository liquidacionRepository;

    @Autowired
    SpringDataLiquidacionRepository springDataLiquidacion;

    @Autowired MockMvc mockMvc;
    @Autowired OtRepository otRepository;
    @Autowired TecnicoRepository tecnicoRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired SpringDataOtRepository springDataOt;
    @Autowired SpringDataTecnicoRepository springDataTecnico;
    @Autowired SpringDataOtEstadoHistorialRepository springDataHistorial;
    @Autowired SpringDataUsuarioRepository usuarioRepository;
    @Autowired RequerimientoInsumoRepository requerimientoRepository;
    @Autowired ProveedorRepository proveedorRepository;
    @Autowired SpringDataRequerimientoInsumoRepository springDataRequerimiento;
    @Autowired SpringDataOfertaInsumoRepository springDataOferta;
    @Autowired SpringDataProveedorRepository springDataProveedor;
    @Autowired JwtTokenIssuer tokenIssuer;

    @BeforeEach
    @AfterEach
    void cleanup() {
        springDataOferta.deleteAll();
        springDataRequerimiento.deleteAll();
        springDataProveedor.deleteAll();
        springDataHistorial.deleteAll();
        springDataLiquidacion.deleteAll();
        springDataOt.deleteAll();
        springDataTecnico.deleteAll();
        clienteRepository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    void walksFromAssignedToFinalizedAndBlocksTheTechnicianUntilHeDepositsTheFee() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-flujo@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-flujo@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otAsignada(cliente.getId(), tecnicoId, Instant.now());

        String clienteToken = jwt(clienteUsuario, Rol.CLIENTE);
        String tecnicoToken = jwt(tecnicoUsuario, Rol.TECNICO);

        // WS5: la visita debe estar paga antes de que el tecnico salga. Desde
        // ASIGNADA el pago solo registra el cobro (no transiciona el estado).
        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/pagar-visita")
                        .header("Authorization", "Bearer " + clienteToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"medioPago\":\"NEQUI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ASIGNADA"));

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/iniciar-desplazamiento")
                        .header("Authorization", "Bearer " + tecnicoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_CAMINO"));

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/diagnostico")
                        .header("Authorization", "Bearer " + tecnicoToken)
                        .contentType(MediaType.APPLICATION_JSON).content(DIAGNOSTICO_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_DIAGNOSTICO"))
                .andExpect(jsonPath("$.diagnostico.fallaDetectada").value("Compresor averiado"))
                .andExpect(jsonPath("$.presupuesto.costoManoObra").value(120000.00));

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/presupuesto/aprobar")
                        .header("Authorization", "Bearer " + clienteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_REPARACION"));

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/finalizar")
                        .header("Authorization", "Bearer " + tecnicoToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"medioPago\":\"TRANSFERENCIA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"));

        assertThat(otRepository.buscarPorId(ot.getId()))
                .hasValueSatisfying(found -> {
                    assertThat(found.getEstado()).isEqualTo(EstadoOt.FINALIZADA);
                    assertThat(found.getDiagnostico().fallaDetectada()).isEqualTo("Compresor averiado");
                    assertThat(found.getPresupuesto().costoRepuestos()).isEqualByComparingTo("350000.00");
                });
        assertThat(tecnicoRepository.findByIdAndActivoTrue(tecnicoId))
                .hasValueSatisfying(found -> assertThat(found.getEstadoOperativo())
                        .isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION));
        // El cobro queda liquidado en la misma operacion (presupuesto mas visita, 15 %).
        assertThat(liquidacionRepository.buscarPorOt(ot.getId())).hasValueSatisfying(liquidacion -> {
            BigDecimal visita = otRepository.buscarPorId(ot.getId()).orElseThrow().getTarifaVisita();
            assertThat(liquidacion.getMontoCobrado()).isEqualByComparingTo(
                    new BigDecimal("470000.00").add(visita == null ? BigDecimal.ZERO : visita));
            assertThat(liquidacion.getMedioPago()).isEqualTo(MedioPago.TRANSFERENCIA);
        });
        assertThat(springDataHistorial.findByOtIdOrderByOcurridoEnAscIdAsc(ot.getId().valor()))
                .extracting(OtEstadoHistorialJpaEntity::getEstadoDestino)
                .containsExactly(EstadoOt.EN_CAMINO, EstadoOt.EN_DIAGNOSTICO, EstadoOt.EN_REPARACION,
                        EstadoOt.FINALIZADA);
    }

    @Test
    void rejectingTheBudgetCancelsWithTheVisitFeeAndReleasesTheTechnician() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-rechaza@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-rechaza@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otEnDiagnostico(cliente.getId(), tecnicoId);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/presupuesto/rechazar")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Muy costoso\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.motivoCancelacion").value("RECHAZO_PRESUPUESTO"));

        assertThat(otRepository.buscarPorId(ot.getId()))
                .hasValueSatisfying(found -> {
                    assertThat(found.getEstado()).isEqualTo(EstadoOt.CANCELADA);
                    assertThat(found.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.RECHAZO_PRESUPUESTO);
                    assertThat(found.getTarifaVisita()).isEqualByComparingTo("30000");
                    assertThat(found.getDistanciaKm()).isZero();
                    assertThat(found.getTarifaFuente()).isEqualTo(TarifaFuente.LINEAL);
                });
        assertThat(tecnicoRepository.findByIdAndActivoTrue(tecnicoId))
                .hasValueSatisfying(found -> assertThat(found.getEstadoOperativo())
                        .isEqualTo(EstadoOperativo.DISPONIBLE));
    }

    @Test
    void cancellingOutsideTheFreeWindowChargesTheVisitFee() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-tarde@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-tarde@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otAsignada(cliente.getId(), tecnicoId, Instant.now().minus(Duration.ofMinutes(20)));

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/cancelar")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Ya no la necesito\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.canceladaPor").value("CLIENTE"));

        assertThat(otRepository.buscarPorId(ot.getId()))
                .hasValueSatisfying(found -> {
                    assertThat(found.getTarifaVisita()).isEqualByComparingTo("30000");
                    assertThat(found.getDistanciaKm()).isZero();
                    assertThat(found.getTarifaFuente()).isEqualTo(TarifaFuente.LINEAL);
                });
    }

    @Test
    void cancellingInsideTheFreeWindowHasNoVisitFee() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-temprano@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-temprano@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otAsignada(cliente.getId(), tecnicoId, Instant.now().minus(Duration.ofMinutes(1)));

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/cancelar")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Me arrepenti\"}"))
                .andExpect(status().isOk());

        assertThat(otRepository.buscarPorId(ot.getId()))
                .hasValueSatisfying(found -> assertThat(found.getTarifaVisita()).isNull());
    }

    @Test
    void cancellingWithoutAReasonIsRejectedAndLeavesTheStateUnchanged() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-sin-motivo@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-sin-motivo@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otAsignada(cliente.getId(), tecnicoId, Instant.now());

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/cancelar")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(otRepository.buscarPorId(ot.getId()))
                .hasValueSatisfying(found -> assertThat(found.getEstado()).isEqualTo(EstadoOt.ASIGNADA));
    }

    @Test
    void cancellingOnceRepairStartedIsAConflict() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-reparacion@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-reparacion@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otEnEstado(cliente.getId(), tecnicoId, EstadoOt.EN_REPARACION, Instant.now(), null);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/cancelar")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Ya no\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void aNonAssignedTechnicianCannotStartTheDisplacement() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-intruso@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long duenoUsuario = crearUsuario("tecnico-dueno-ot@example.com", Rol.TECNICO);
        TecnicoId dueno = crearTecnico(duenoUsuario, true);
        Long intrusoUsuario = crearUsuario("tecnico-intruso-ot@example.com", Rol.TECNICO);
        crearTecnico(intrusoUsuario, false);
        Ot ot = otAsignada(cliente.getId(), dueno, Instant.now());

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/iniciar-desplazamiento")
                        .header("Authorization", "Bearer " + jwt(intrusoUsuario, Rol.TECNICO)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void rejectsUnauthenticatedDiagnosis() throws Exception {
        mockMvc.perform(post("/api/v1/ot/" + UUID.randomUUID() + "/diagnostico")
                        .contentType(MediaType.APPLICATION_JSON).content(DIAGNOSTICO_PAYLOAD))
                .andExpect(status().isUnauthorized());
    }

    /**
     * disp.S1.1 + AD5: a diagnóstico declaring insumo lines creates a request
     * linked to the OT and technician, and the lines stay in the despacho tables
     * instead of the OT diagnóstico JSON column.
     */
    @Test
    void aDiagnosisWithInsumosBroadcastsARequestOutsideTheDiagnosisJson() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-insumos@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-insumos@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        crearProveedorActivo("900-INS", "prov.insumos@example.com");
        Ot ot = otEnEstado(cliente.getId(), tecnicoId, EstadoOt.EN_CAMINO, Instant.now(), null);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/diagnostico")
                        .header("Authorization", "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO))
                        .contentType(MediaType.APPLICATION_JSON).content(DIAGNOSTICO_CON_INSUMOS_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_DIAGNOSTICO"))
                .andExpect(jsonPath("$.diagnostico.fallaDetectada").value("Compresor averiado"));

        assertThat(requerimientoRepository.buscarPorOt(ot.getId().valor()))
                .singleElement()
                .satisfies(req -> {
                    assertThat(req.getEstado()).isEqualTo(EstadoRequerimiento.SOLICITADO);
                    assertThat(req.getOtId()).isEqualTo(ot.getId().valor());
                    assertThat(req.getItems()).extracting(RequerimientoInsumoItem::getDescripcion)
                            .containsExactly("Filtro secadora", "Bimetalico universal L55");
                });
        assertThat(springDataRequerimiento.findByOtId(ot.getId().valor())).hasSize(1);
        assertThat(springDataOferta.findAll()).hasSize(1);
    }

    /**
     * Presupuesto diferido: con insumos los repuestos esperan el precio del
     * proveedor; el cliente no puede aprobar hasta que el tecnico lo complete.
     */
    @Test
    void elPresupuestoDiferidoTomaLosRepuestosDelPrecioDelProveedor() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-diferido@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-diferido@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        crearProveedorActivo("900-DIF", "prov.diferido@example.com");
        Ot ot = otEnEstado(cliente.getId(), tecnicoId, EstadoOt.EN_CAMINO, Instant.now(), null);
        String base = "/api/v1/ot/" + ot.getId().valor();
        String tecnico = "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO);
        String diferido = DIAGNOSTICO_CON_INSUMOS_PAYLOAD.replace("]}", "],\"presupuestoDiferido\":true}");

        mockMvc.perform(post(base + "/diagnostico").header("Authorization", tecnico)
                        .contentType(MediaType.APPLICATION_JSON).content(diferido))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presupuesto.repuestosPendientes").value(true))
                .andExpect(jsonPath("$.presupuesto.costoRepuestos").value(0));

        mockMvc.perform(post(base + "/presupuesto/aprobar")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE)))
                .andExpect(status().isConflict());

        // El pedido sigue abierto: todavia no hay precio que sumar.
        mockMvc.perform(post(base + "/presupuesto/repuestos").header("Authorization", tecnico))
                .andExpect(status().isConflict());

        var requerimiento = requerimientoRepository.buscarPorOt(ot.getId().valor()).get(0);
        requerimientoRepository.intentarAsignar(requerimiento.getId(), Instant.now(), 30, 2.0,
                new java.math.BigDecimal("65000"));

        mockMvc.perform(post(base + "/presupuesto/repuestos").header("Authorization", tecnico)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"repuestosPropios\":5000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presupuesto.repuestosPendientes").value(false))
                .andExpect(jsonPath("$.presupuesto.costoRepuestos").value(70000));
    }

    @Test
    void completarElPresupuestoExigeSesionYSerElTecnicoAsignado() throws Exception {
        mockMvc.perform(post("/api/v1/ot/" + UUID.randomUUID() + "/presupuesto/repuestos"))
                .andExpect(status().isUnauthorized());

        Long clienteUsuario = crearUsuario("cliente-comp-403@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long duenoUsuario = crearUsuario("tecnico-comp-dueno@example.com", Rol.TECNICO);
        TecnicoId dueno = crearTecnico(duenoUsuario, true);
        Long intrusoUsuario = crearUsuario("tecnico-comp-intruso@example.com", Rol.TECNICO);
        crearTecnico(intrusoUsuario, false);
        Ot ot = otEnEstado(cliente.getId(), dueno, EstadoOt.EN_DIAGNOSTICO, Instant.now(), null);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/presupuesto/repuestos")
                        .header("Authorization", "Bearer " + jwt(intrusoUsuario, Rol.TECNICO)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/presupuesto/repuestos")
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE)))
                .andExpect(status().isForbidden());
    }

    /** disp.S1.2: zero insumo lines create no request and leave the flow unchanged. */
    @Test
    void aDiagnosisWithoutInsumosCreatesNoRequest() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-sin-insumos@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-sin-insumos@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        crearProveedorActivo("900-NONE", "prov.none@example.com");
        Ot ot = otEnEstado(cliente.getId(), tecnicoId, EstadoOt.EN_CAMINO, Instant.now(), null);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/diagnostico")
                        .header("Authorization", "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO))
                        .contentType(MediaType.APPLICATION_JSON).content(DIAGNOSTICO_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_DIAGNOSTICO"));

        assertThat(requerimientoRepository.buscarPorOt(ot.getId().valor())).isEmpty();
    }

    /** disp.S2.1: only the assigned technician may declare insumos; another gets 403. */
    @Test
    void aNonAssignedTechnicianCannotDeclareInsumosAndCreatesNoRequest() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-intruso-ins@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long duenoUsuario = crearUsuario("tecnico-dueno-ins@example.com", Rol.TECNICO);
        TecnicoId dueno = crearTecnico(duenoUsuario, true);
        Long intrusoUsuario = crearUsuario("tecnico-intruso-ins@example.com", Rol.TECNICO);
        crearTecnico(intrusoUsuario, false);
        Ot ot = otEnEstado(cliente.getId(), dueno, EstadoOt.EN_CAMINO, Instant.now(), null);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/diagnostico")
                        .header("Authorization", "Bearer " + jwt(intrusoUsuario, Rol.TECNICO))
                        .contentType(MediaType.APPLICATION_JSON).content(DIAGNOSTICO_CON_INSUMOS_PAYLOAD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        assertThat(requerimientoRepository.buscarPorOt(ot.getId().valor())).isEmpty();
    }

    /**
     * aux.S5.1 (presupuesto half): the client budget never charges auxiliares.
     * Even when the OT was accepted declaring three auxiliares, the presented
     * budget is exactly the declared mano de obra + repuestos; the headcount
     * rides the OT but contributes no amount.
     */
    @Test
    void elPresupuestoNoCobraAuxiliaresAunqueLaOtLosDeclare() throws Exception {
        Long clienteUsuario = crearUsuario("cliente-aux-presupuesto@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tecnico-aux-presupuesto@example.com", Rol.TECNICO);
        TecnicoId tecnicoId = crearTecnico(tecnicoUsuario, true);
        Ot ot = otEnCaminoConAuxiliares(cliente.getId(), tecnicoId, 3);

        mockMvc.perform(post("/api/v1/ot/" + ot.getId().valor() + "/diagnostico")
                        .header("Authorization", "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO))
                        .contentType(MediaType.APPLICATION_JSON).content(DIAGNOSTICO_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_DIAGNOSTICO"))
                .andExpect(jsonPath("$.auxiliaresRequeridos").value(3))
                .andExpect(jsonPath("$.presupuesto.costoManoObra").value(120000.00))
                .andExpect(jsonPath("$.presupuesto.costoRepuestos").value(350000.00));

        assertThat(otRepository.buscarPorId(ot.getId()))
                .hasValueSatisfying(found -> {
                    assertThat(found.getAuxiliaresRequeridos()).isEqualTo(3);
                    Presupuesto presupuesto = found.getPresupuesto();
                    // Only the two declared components: 120,000 + 350,000. There
                    // is no auxiliar term anywhere in the budget.
                    assertThat(presupuesto.costoManoObra().add(presupuesto.costoRepuestos()))
                            .isEqualByComparingTo("470000.00");
                });
    }

    /** Eligible for the radius broadcast: active, approved and ~2 km from the service location. */
    private void crearProveedorActivo(String nit, String correo) {
        Long usuarioId = crearUsuario(correo, Rol.PROVEEDOR);
        Proveedor proveedor = Proveedor.crear(usuarioId, "Suministros " + nit, nit, "3105550001", null,
                new Point(UBICACION_SERVICIO.latitud() + 0.018, UBICACION_SERVICIO.longitud()), Set.of());
        proveedor.aprobarValidacion(LocalDate.of(2026, 1, 1), List.of(
                new com.sena.cold_day.core.modules.proveedores.domain.entities.DocumentoProveedor(1L,
                        proveedor.getId(), "RUT", LocalDate.of(2099, 1, 1))));
        proveedorRepository.save(proveedor);
    }

    private Ot otAsignada(ClienteId clienteId, TecnicoId tecnicoId, Instant asignadaEn) {
        return otEnEstado(clienteId, tecnicoId, EstadoOt.ASIGNADA, asignadaEn, null);
    }

    private Ot otEnDiagnostico(ClienteId clienteId, TecnicoId tecnicoId) {
        Presupuesto presupuesto = new Presupuesto(new BigDecimal("120000.00"), new BigDecimal("350000.00"),
                Instant.now());
        return otEnEstado(clienteId, tecnicoId, EstadoOt.EN_DIAGNOSTICO, Instant.now(), presupuesto);
    }

    private Ot otEnEstado(ClienteId clienteId, TecnicoId tecnicoId, EstadoOt estado, Instant asignadaEn,
            Presupuesto presupuesto) {
        Ot ot = Ot.reconstituir(OtId.nueva(), clienteId, tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", UBICACION_SERVICIO, estado, 10.0,
                Instant.now().plusSeconds(3600), Instant.now(), asignadaEn, null, null, null, null, null,
                presupuesto);
        return otRepository.save(ot);
    }

    /** An OT in {@code EN_CAMINO} carrying a declared auxiliar headcount (aux.S5.1). */
    private Ot otEnCaminoConAuxiliares(ClienteId clienteId, TecnicoId tecnicoId, int auxiliaresRequeridos) {
        Ot ot = Ot.reconstituir(OtId.nueva(), clienteId, tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", UBICACION_SERVICIO, EstadoOt.EN_CAMINO, 10.0,
                Instant.now().plusSeconds(3600), Instant.now(), Instant.now(), null, null, null, null,
                null, null, null, null, auxiliaresRequeridos);
        return otRepository.save(ot);
    }

    private TecnicoId crearTecnico(Long usuarioId, boolean ocupado) {
        Tecnico tecnico = Tecnico.crear(usuarioId, "ID-" + UUID.randomUUID(),
                Set.of(CategoriaServicio.REFRIGERACION), Set.of());
        tecnico.aprobarValidacion(LocalDate.now());
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);
        if (ocupado) {
            tecnico.aceptarOrden();
        }
        tecnico.actualizarUbicacion(UBICACION_SERVICIO, Instant.now());
        return tecnicoRepository.save(tecnico).getId();
    }

    private Cliente crearCliente(Long usuarioId) {
        return clienteRepository.save(Cliente.registrar(new UsuarioId(usuarioId), TipoCliente.B2C,
                DireccionPrincipal.sinUbicacion("Calle 1", "Bogota", "Centro")));
    }

    private Long crearUsuario(String correo, Rol rol) {
        PasswordEncoderPort encoder = new PasswordEncoderPort() {
            public String encode(String p) { return "fake:" + p; }
            public boolean matches(String p, String h) { return ("fake:" + p).equals(h); }
        };
        Usuario usuario = Usuario.registrar("Ana", correo, "secreto", "3001234567", null, rol, true, encoder);
        return usuarioRepository.save(UsuarioJpaEntity.fromDomain(usuario)).getId();
    }

    private String jwt(Long usuarioId, Rol rol) {
        return tokenIssuer.emitir(new UsuarioId(usuarioId), rol, 0).valor();
    }
}
