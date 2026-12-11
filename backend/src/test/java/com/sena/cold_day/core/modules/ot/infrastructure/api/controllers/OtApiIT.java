package com.sena.cold_day.core.modules.ot.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.clientes.domain.aggregates.Cliente;
import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.DireccionPrincipal;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.TipoCliente;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.infrastructure.persistence.SpringDataOtEstadoHistorialRepository;
import com.sena.cold_day.core.modules.ot.infrastructure.persistence.SpringDataOtRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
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
 * OT REST surface owned by PR5 (task 5.6): creation records {@code SOLICITADA}
 * then advances to {@code BUSCANDO_TECNICO}; state-machine guards surface as
 * 409, unknown orders as 404 and anonymous creation as 401.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OtApiIT {

    private static final String PAYLOAD = "{\"categoriaServicio\":\"REFRIGERACION\","
            + "\"descripcionFalla\":\"No enciende\",\"evidenciaUrls\":[\"http://foto\"],"
            + "\"direccion\":\"Calle 1\",\"latitud\":4.6,\"longitud\":-74.0}";

    @Autowired MockMvc mockMvc;
    @Autowired OtRepository otRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired TecnicoRepository tecnicoRepository;
    @Autowired SpringDataUsuarioRepository usuarioRepository;
    @Autowired SpringDataTecnicoRepository springDataTecnico;
    @Autowired SpringDataOtRepository springDataOt;
    @Autowired SpringDataOtEstadoHistorialRepository springDataHistorial;
    @Autowired JwtTokenIssuer tokenIssuer;

    @BeforeEach
    @AfterEach
    void cleanup() {
        springDataHistorial.deleteAll();
        springDataOt.deleteAll();
        // Technicians reference usuarios, so they go before the users are wiped.
        springDataTecnico.deleteAll();
        clienteRepository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    void createsTheOrderAndRecordsTheInitialStateTransition() throws Exception {
        Long usuarioId = crearUsuario("cliente-ot@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(usuarioId);

        String body = mockMvc.perform(post("/api/v1/ot")
                        .header("Authorization", "Bearer " + jwt(usuarioId, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                // The human-readable handle (T1) travels with the order. Only the
                // shape is asserted: the number depends on how many orders the
                // shared test database already holds.
                .andExpect(jsonPath("$.codigo").value(matchesPattern("^OT-\\d{4}-\\d{4,}$")))
                .andExpect(jsonPath("$.clienteId").value(cliente.getId().valor().toString()))
                .andExpect(jsonPath("$.estado").value("BUSCANDO_TECNICO"))
                // T2: la prioridad es un campo real del contrato y toda orden
                // creada nace en MEDIA (el cliente no la elige).
                .andExpect(jsonPath("$.prioridad").value("MEDIA"))
                .andExpect(jsonPath("$.radioKm").value(10.0))
                // Exposed even before acceptance: defaults to zero.
                .andExpect(jsonPath("$.auxiliaresRequeridos").value(0))
                .andReturn().getResponse().getContentAsString();

        String otId = com.jayway.jsonpath.JsonPath.read(body, "$.id");
        mockMvc.perform(get("/api/v1/ot/" + otId + "/historial")
                        .header("Authorization", "Bearer " + jwt(usuarioId, Rol.CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estadoDestino").value("SOLICITADA"))
                .andExpect(jsonPath("$[0].actor").value("CLIENTE"))
                .andExpect(jsonPath("$[1].estadoOrigen").value("SOLICITADA"))
                .andExpect(jsonPath("$[1].estadoDestino").value("BUSCANDO_TECNICO"));
    }

    /**
     * T2: the display names are not a list-only nicety. An OT read from the
     * detail endpoint and an OT returned by a mutation carry the same client and
     * technician names the listing already carried; on an unassigned order the
     * client is still named and the technician is honestly absent.
     */
    @Test
    void theDetailOfAnAssignedOrderCarriesTheClientAndTechnicianNames() throws Exception {
        Long clienteUsuario = crearUsuario("nombres-cliente@example.com", Rol.CLIENTE, "Cliente Ana");
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("nombres-tecnico@example.com", Rol.TECNICO, "Tecnico Luis");
        TecnicoId tecnicoId = tecnicoRepository.save(Tecnico.crear(tecnicoUsuario,
                "ID-" + UUID.randomUUID(), Set.of(CategoriaServicio.REFRIGERACION), Set.of())).getId();
        Instant ahora = Instant.parse("2026-09-14T10:00:00Z");
        // EN_CAMINO: the paid-visit gate guards ASIGNADA -> EN_CAMINO (Ot#iniciarDesplazamiento),
        // and this test is about the names, not about the fee.
        Ot enCamino = otRepository.save(Ot.reconstituir(OtId.nueva(), cliente.getId(), tecnicoId,
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1", new Point(4.6, -74.0),
                EstadoOt.EN_CAMINO, 10.0, ahora.plusSeconds(60), ahora, ahora, null, null, null, null,
                null, null));

        mockMvc.perform(get("/api/v1/ot/" + enCamino.getId().valor())
                        .header("Authorization", "Bearer " + jwt(clienteUsuario, Rol.CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNombre").value("Cliente Ana"))
                .andExpect(jsonPath("$.tecnicoNombre").value("Tecnico Luis"));

        // A mutation response is built on the same path as the detail: the
        // technician confirming arrival must see the same names.
        mockMvc.perform(post("/api/v1/ot/" + enCamino.getId().valor() + "/llegada")
                        .header("Authorization", "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO)))
                .andExpect(status().isOk())
                // Arrival is a fact, not a transition: the state stays EN_CAMINO.
                .andExpect(jsonPath("$.estado").value("EN_CAMINO"))
                .andExpect(jsonPath("$.clienteNombre").value("Cliente Ana"))
                .andExpect(jsonPath("$.tecnicoNombre").value("Tecnico Luis"));
    }

    /**
     * El telefono del cliente es un dato personal: solo lo recibe el tecnico
     * asignado, y solo mientras la orden esta en su poder.
     */
    @Test
    void onlyTheAssignedTechnicianReadsTheClientPhoneWhileTheOrderIsActive() throws Exception {
        Long clienteUsuario = crearUsuario("tel-cliente@example.com", Rol.CLIENTE, "Cliente Ana");
        Cliente cliente = crearCliente(clienteUsuario);
        Long tecnicoUsuario = crearUsuario("tel-tecnico@example.com", Rol.TECNICO, "Tecnico Luis");
        TecnicoId tecnicoId = tecnicoRepository.save(Tecnico.crear(tecnicoUsuario,
                "ID-" + UUID.randomUUID(), Set.of(CategoriaServicio.REFRIGERACION), Set.of())).getId();
        Long adminUsuario = crearUsuario("tel-admin@example.com", Rol.ADMINISTRADOR);
        Instant ahora = Instant.parse("2026-09-14T10:00:00Z");

        for (EstadoOt estado : List.of(EstadoOt.ASIGNADA, EstadoOt.EN_CAMINO, EstadoOt.EN_DIAGNOSTICO,
                EstadoOt.EN_REPARACION)) {
            Ot activa = otRepository.save(ordenEn(estado, cliente, tecnicoId, ahora));
            mockMvc.perform(get("/api/v1/ot/" + activa.getId().valor())
                            .header("Authorization", "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clienteTelefono").value("3001234567"));
        }

        Ot enCamino = otRepository.save(ordenEn(EstadoOt.EN_CAMINO, cliente, tecnicoId, ahora));
        for (String token : List.of(jwt(clienteUsuario, Rol.CLIENTE), jwt(adminUsuario, Rol.ADMINISTRADOR))) {
            mockMvc.perform(get("/api/v1/ot/" + enCamino.getId().valor())
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clienteTelefono").value(nullValue()));
        }

        for (EstadoOt estado : List.of(EstadoOt.FINALIZADA, EstadoOt.CANCELADA, EstadoOt.DISPUTADA)) {
            Ot cerrada = otRepository.save(ordenEn(estado, cliente, tecnicoId, ahora));
            mockMvc.perform(get("/api/v1/ot/" + cerrada.getId().valor())
                            .header("Authorization", "Bearer " + jwt(tecnicoUsuario, Rol.TECNICO)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clienteTelefono").value(nullValue()));
        }
    }

    private Ot ordenEn(EstadoOt estado, Cliente cliente, TecnicoId tecnicoId, Instant ahora) {
        return Ot.reconstituir(OtId.nueva(), cliente.getId(), tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", new Point(4.6, -74.0), estado, 10.0,
                ahora.plusSeconds(60), ahora, ahora, null, null, null, null, null, null);
    }

    @Test
    void theResponseOfAnUnassignedOrderCarriesOnlyTheClientName() throws Exception {
        Long usuarioId = crearUsuario("sin-tecnico@example.com", Rol.CLIENTE, "Cliente Ana");
        crearCliente(usuarioId);
        String token = jwt(usuarioId, Rol.CLIENTE);

        String body = mockMvc.perform(post("/api/v1/ot")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clienteNombre").value("Cliente Ana"))
                .andExpect(jsonPath("$.tecnicoNombre").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        String otId = com.jayway.jsonpath.JsonPath.read(body, "$.id");

        mockMvc.perform(get("/api/v1/ot/" + otId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNombre").value("Cliente Ana"))
                .andExpect(jsonPath("$.tecnicoNombre").value(nullValue()));
    }

    /**
     * D1 (dual-role-cliente-ot): a technician who requested the service as a
     * client opens their own order. The listing already returned it; the detail
     * used to answer 403 only because the caller also held the TECNICO
     * capability, which subtracted access they already had as the owner.
     */
    @Test
    void theDualRoleClientOwnerReadsTheOrderTheyRequested() throws Exception {
        Long usuarioId = crearUsuario("dual-detail@example.com", Rol.TECNICO);
        Cliente cliente = crearCliente(usuarioId);
        Instant ahora = Instant.parse("2026-10-27T10:00:00Z");
        Ot propia = otRepository.save(Ot.reconstituir(OtId.nueva(), cliente.getId(), null,
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1",
                new Point(4.6, -74.0), EstadoOt.BUSCANDO_TECNICO, 10.0, ahora.plusSeconds(60), ahora,
                null, null, null, null, null, null, null));
        String dual = tokenIssuer.emitir(new UsuarioId(usuarioId), Set.of(Rol.CLIENTE, Rol.TECNICO),
                Rol.TECNICO, 0).valor();

        mockMvc.perform(get("/api/v1/ot/" + propia.getId().valor()).header("Authorization", "Bearer " + dual))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(propia.getId().valor().toString()))
                .andExpect(jsonPath("$.clienteId").value(cliente.getId().valor().toString()));

        mockMvc.perform(get("/api/v1/ot/" + propia.getId().valor() + "/historial")
                        .header("Authorization", "Bearer " + dual))
                .andExpect(status().isOk());

        // Tracking is a privacy endpoint: access shows up as "no location yet"
        // (404), never as the authorization 403.
        mockMvc.perform(get("/api/v1/ot/" + propia.getId().valor() + "/tecnico-ubicacion")
                        .header("Authorization", "Bearer " + dual))
                .andExpect(status().isNotFound());
    }

    /**
     * The OT read carries its append-only history, so the client renders the
     * audit trail from the read it already makes instead of asking for it
     * separately (and showing an empty timeline against the real backend).
     */
    @Test
    void theDetailOfAnOrderCarriesItsStateHistory() throws Exception {
        Long usuarioId = crearUsuario("cliente-historial@example.com", Rol.CLIENTE);
        crearCliente(usuarioId);
        String token = jwt(usuarioId, Rol.CLIENTE);

        String body = mockMvc.perform(post("/api/v1/ot")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String otId = com.jayway.jsonpath.JsonPath.read(body, "$.id");

        mockMvc.perform(get("/api/v1/ot/" + otId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historial[0].estadoDestino").value("SOLICITADA"))
                .andExpect(jsonPath("$.historial[0].actor").value("CLIENTE"))
                .andExpect(jsonPath("$.historial[1].estadoOrigen").value("SOLICITADA"))
                .andExpect(jsonPath("$.historial[1].estadoDestino").value("BUSCANDO_TECNICO"));
    }

    @Test
    void rejectsUnauthenticatedCreation() throws Exception {        mockMvc.perform(post("/api/v1/ot").contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsNotFoundForAnUnknownOrder() throws Exception {
        Long usuarioId = crearUsuario("sin-ot@example.com", Rol.CLIENTE);
        crearCliente(usuarioId);

        mockMvc.perform(get("/api/v1/ot/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + jwt(usuarioId, Rol.CLIENTE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void returnsNotFoundWhenThePrincipalHasNoClientProfile() throws Exception {
        Long usuarioId = crearUsuario("sin-perfil-ot@example.com", Rol.CLIENTE);

        mockMvc.perform(post("/api/v1/ot")
                        .header("Authorization", "Bearer " + jwt(usuarioId, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsAnIllegalTransitionWithConflict() throws Exception {
        Long usuarioId = crearUsuario("conflicto-ot@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(usuarioId);
        Instant ahora = Instant.parse("2026-09-14T10:00:00Z");
        Ot terminal = Ot.crear(cliente.getId(), CategoriaServicio.REFRIGERACION, "No enciende", List.of(),
                "Calle 1", new Point(4.6, -74.0), ahora);
        terminal.iniciarBusqueda(10.0, ahora.plusSeconds(60), ActorOt.CLIENTE, ahora);
        terminal.agotarOpciones(ActorOt.SISTEMA, ahora.plusSeconds(60));
        Ot persisted = otRepository.save(terminal);

        mockMvc.perform(post("/api/v1/ot/" + persisted.getId().valor() + "/cancelar")
                        .header("Authorization", "Bearer " + jwt(usuarioId, Rol.CLIENTE)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(otRepository.buscarPorId(persisted.getId()))
                .hasValueSatisfying(found -> assertThat(found.getEstado())
                        .isEqualTo(EstadoOt.SIN_TECNICOS_DISPONIBLES));
    }

    @Test
    void cancelsAnOrderBeforeRepairThroughTheGuard() throws Exception {
        Long usuarioId = crearUsuario("cancelar-ot@example.com", Rol.CLIENTE);
        Cliente cliente = crearCliente(usuarioId);
        Instant ahora = Instant.parse("2026-09-14T10:00:00Z");
        Ot buscando = Ot.crear(cliente.getId(), CategoriaServicio.REFRIGERACION, "No enciende", List.of(),
                "Calle 1", new Point(4.6, -74.0), ahora);
        buscando.iniciarBusqueda(10.0, ahora.plusSeconds(60), ActorOt.CLIENTE, ahora);
        Ot persisted = otRepository.save(buscando);

        mockMvc.perform(post("/api/v1/ot/" + persisted.getId().valor() + "/cancelar")
                        .header("Authorization", "Bearer " + jwt(usuarioId, Rol.CLIENTE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Ya no la necesito\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.canceladaPor").value("CLIENTE"));

        assertThat(otRepository.buscarPorId(persisted.getId()))
                .hasValueSatisfying(found -> assertThat(found.getEstado()).isEqualTo(EstadoOt.CANCELADA));
    }

    /**
     * B1: "my orders" is scoped to the client profile, not to the CLIENTE role.
     * A technician without a client profile must see the business state "no
     * client profile" (404), which is what the panel renders as the
     * missing-profile state — a 403 role rejection would never reach it.
     */
    @Test
    void aTechnicianWithoutClientProfileGetsTheMissingProfileNotFound() throws Exception {
        Long usuarioId = crearUsuario("tec-sin-perfil-cli@example.com", Rol.TECNICO);
        tecnicoRepository.save(Tecnico.crear(usuarioId, "ID-" + UUID.randomUUID(),
                Set.of(CategoriaServicio.REFRIGERACION), Set.of()));

        mockMvc.perform(get("/api/v1/clientes/me/ots").header("Authorization", "Bearer " + jwt(usuarioId, Rol.TECNICO)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message",
                        containsString("No existe un perfil de cliente para el usuario")));
    }

    /** B1: the same technician with a client profile reads only their own orders. */
    @Test
    void aTechnicianWithAClientProfileReadsOnlyTheirOwnOrders() throws Exception {
        Long usuarioId = crearUsuario("tec-con-perfil-cli@example.com", Rol.TECNICO);
        tecnicoRepository.save(Tecnico.crear(usuarioId, "ID-" + UUID.randomUUID(),
                Set.of(CategoriaServicio.REFRIGERACION), Set.of()));
        Cliente propio = crearCliente(usuarioId);
        Ot propia = otRepository.save(otDe(propio));

        mockMvc.perform(get("/api/v1/clientes/me/ots").header("Authorization", "Bearer " + jwt(usuarioId, Rol.TECNICO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(propia.getId().valor().toString()))
                .andExpect(jsonPath("$[0].clienteId").value(propio.getId().valor().toString()));
    }

    @Test
    void myOrdersRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/clientes/me/ots")).andExpect(status().isUnauthorized());
    }

    /** B1: the listing is scoped by the caller's client profile, never by id. */
    @Test
    void myOrdersDoesNotLeakAnotherClientsOrders() throws Exception {
        Long usuarioA = crearUsuario("iso-a@example.com", Rol.CLIENTE);
        Cliente clienteA = crearCliente(usuarioA);
        otRepository.save(otDe(clienteA));

        Long usuarioB = crearUsuario("iso-b@example.com", Rol.CLIENTE);
        Cliente clienteB = crearCliente(usuarioB);
        Ot otB = otRepository.save(otDe(clienteB));

        mockMvc.perform(get("/api/v1/clientes/me/ots").header("Authorization", "Bearer " + jwt(usuarioB, Rol.CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(otB.getId().valor().toString()));
    }

    /**
     * B2: denial over HTTP. A technician who neither owns the order nor is the
     * assigned one is rejected by the participation rule, not admitted by the
     * endpoint-level role gate.
     */
    @Test
    void aTechnicianWhoNeitherOwnsNorIsAssignedTheOrderIsDenied() throws Exception {
        Long duenoUsuario = crearUsuario("deny-tec-dueno@example.com", Rol.CLIENTE);
        Cliente dueno = crearCliente(duenoUsuario);
        Long asignadoUsuario = crearUsuario("deny-tec-asignado@example.com", Rol.TECNICO);
        TecnicoId asignado = tecnicoRepository.save(Tecnico.crear(asignadoUsuario, "ID-" + UUID.randomUUID(),
                Set.of(CategoriaServicio.REFRIGERACION), Set.of())).getId();
        Ot orden = otRepository.save(otDe(dueno, asignado));

        Long otroUsuario = crearUsuario("deny-tec-otro@example.com", Rol.TECNICO);
        tecnicoRepository.save(Tecnico.crear(otroUsuario, "ID-" + UUID.randomUUID(),
                Set.of(CategoriaServicio.REFRIGERACION), Set.of()));
        String token = jwt(otroUsuario, Rol.TECNICO);

        mockMvc.perform(get("/api/v1/ot/" + orden.getId().valor()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/ot/" + orden.getId().valor() + "/historial")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /** B2: another client, with a profile of their own, still cannot read the order. */
    @Test
    void aDifferentClientIsDeniedTheOrder() throws Exception {
        Long duenoUsuario = crearUsuario("deny-cli-dueno@example.com", Rol.CLIENTE);
        Cliente dueno = crearCliente(duenoUsuario);
        Ot orden = otRepository.save(otDe(dueno));

        Long otroUsuario = crearUsuario("deny-cli-otro@example.com", Rol.CLIENTE);
        crearCliente(otroUsuario);
        String token = jwt(otroUsuario, Rol.CLIENTE);

        mockMvc.perform(get("/api/v1/ot/" + orden.getId().valor()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/ot/" + orden.getId().valor() + "/historial")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    private Ot otDe(Cliente cliente) {
        return otDe(cliente, null);
    }

    private Ot otDe(Cliente cliente, TecnicoId tecnicoId) {
        Instant ahora = Instant.parse("2026-10-27T10:00:00Z");
        return Ot.reconstituir(OtId.nueva(), cliente.getId(), tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", new Point(4.6, -74.0),
                tecnicoId == null ? EstadoOt.BUSCANDO_TECNICO : EstadoOt.ASIGNADA, 10.0,
                ahora.plusSeconds(60), ahora, tecnicoId == null ? null : ahora,
                null, null, null, null, null, null);
    }

    private Cliente crearCliente(Long usuarioId) {
        return clienteRepository.save(Cliente.registrar(new UsuarioId(usuarioId), TipoCliente.B2C,
                DireccionPrincipal.sinUbicacion("Calle 1", "Bogota", "Centro")));
    }

    private Long crearUsuario(String correo, Rol rol) {
        return crearUsuario(correo, rol, "Ana");
    }

    private Long crearUsuario(String correo, Rol rol, String nombre) {
        PasswordEncoderPort encoder = new PasswordEncoderPort() {
            public String encode(String p) { return "fake:" + p; }
            public boolean matches(String p, String h) { return ("fake:" + p).equals(h); }
        };
        Usuario usuario = Usuario.registrar(nombre, correo, "secreto", "3001234567", null, rol, true, encoder);
        return usuarioRepository.save(UsuarioJpaEntity.fromDomain(usuario)).getId();
    }

    private String jwt(Long usuarioId, Rol rol) {
        return tokenIssuer.emitir(new UsuarioId(usuarioId), rol, 0).valor();
    }
}
