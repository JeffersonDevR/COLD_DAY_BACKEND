import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ClientesApi } from './clientes-api';
import { ApiConfig } from './api.config';
import { AuthService } from './auth.service';
import { ToastService } from '../alertas/toast.service';
import { OtApiResponse } from '../models/backend.dto';
import { OtRequest } from '../models/common.models';

function otDto(overrides: Partial<OtApiResponse> = {}): OtApiResponse {
  return {
    id: 'ot1',
    clienteId: 'c1',
    tecnicoId: null,
    estado: 'SOLICITADA',
    categoriaServicio: 'REFRIGERACION',
    descripcionFalla: 'no enfría',
    direccion: 'calle 1',
    radioKm: 10,
    creadaEn: '2026-01-01T00:00:00',
    canceladaPor: null,
    motivoCancelacion: null,
    tarifaVisita: null,
    visitaPagada: false,
    diagnostico: null,
    presupuesto: null,
    latitud: 4.6,
    longitud: -74.1,
    clienteNombre: 'Ana',
    tecnicoNombre: null,
    auxiliaresRequeridos: 0,
    ...overrides,
  };
}

const otRequest: OtRequest = {
  categoriaServicio: 'REFRIGERACION',
  descripcionFalla: 'no enfría',
  direccion: 'calle 1',
  latitud: 4.6,
  longitud: -74.1,
};

describe('ClientesApi', () => {
  let api: ClientesApi;
  let config: ApiConfig;
  let http: HttpTestingController;

  beforeEach(() => {
    window.localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ToastService, useValue: { warning: vi.fn(), error: vi.fn(), success: vi.fn() } },
      ],
    });
    api = TestBed.inject(ClientesApi);
    config = TestBed.inject(ApiConfig);
    http = TestBed.inject(HttpTestingController);
    config.setUseMocks(false);
  });

  afterEach(() => http.verify());

  it('crearOt hace POST /api/v1/ot con el body normalizado', async () => {
    const promise = firstValueFrom(api.crearOt(otRequest, 'c1', 'Ana'));
    const req = http.expectOne('/api/v1/ot');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      serviceCategory: 'REFRIGERACION',
      faultDescription: 'no enfría',
      evidenceUrls: undefined,
      address: 'calle 1',
      latitude: 4.6,
      longitude: -74.1,
    });
    req.flush(otDto());
    expect((await promise).id).toBe('ot1');
  });

  it('getOtsPorCliente traduce la lista', async () => {
    const promise = firstValueFrom(api.getOtsPorCliente('c1'));
    http.expectOne('/api/v1/clientes/me/ots').flush([otDto(), otDto({ id: 'ot2' })]);
    expect((await promise).length).toBe(2);
  });

  it('getOtById traduce la respuesta', async () => {
    const promise = firstValueFrom(api.getOtById('ot1'));
    http.expectOne('/api/v1/ot/ot1').flush(otDto());
    expect((await promise)?.clienteNombre).toBe('Ana');
  });

  it('aprobar y rechazar presupuesto usan sus endpoints', async () => {
    const aprobar = firstValueFrom(api.aprobarPresupuesto('ot1'));
    http.expectOne('/api/v1/ot/ot1/presupuesto/aprobar').flush(null);
    await aprobar;

    const rechazar = firstValueFrom(api.rechazarPresupuesto('ot1', 'caro'));
    const req = http.expectOne('/api/v1/ot/ot1/presupuesto/rechazar');
    expect(req.request.body).toEqual({ reason: 'caro' });
    req.flush(null);
    await rechazar;
  });

  it('aprobarDiagnostico y rechazarDiagnostico delegan al presupuesto', async () => {
    const aprobar = firstValueFrom(api.aprobarDiagnostico('ot1'));
    http.expectOne('/api/v1/ot/ot1/presupuesto/aprobar').flush(null);
    await aprobar;

    const rechazar = firstValueFrom(api.rechazarDiagnostico('ot1', 'no'));
    http.expectOne('/api/v1/ot/ot1/presupuesto/rechazar').flush(null);
    await rechazar;
  });

  it('cancelarOt envía el motivo', async () => {
    const promise = firstValueFrom(api.cancelarOt('ot1', 'ya no'));
    const req = http.expectOne('/api/v1/ot/ot1/cancelar');
    expect(req.request.body).toEqual({ reason: 'ya no' });
    req.flush(null);
    await promise;
  });

  it('calificarServicio hace POST /api/v1/ot/ot1/calificar con {estrellas, comentario}', async () => {
    const promise = firstValueFrom(api.calificarServicio('ot1', 5, 'excelente [Aspectos: Puntualidad]'));
    const req = http.expectOne('/api/v1/ot/ot1/calificar');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ stars: 5, comment: 'excelente [Aspectos: Puntualidad]' });
    req.flush(null);
    await promise;
  });

  it('pagarVisita hace POST /api/v1/ot/ot1/pagar-visita con {medioPago}', async () => {
    const promise = firstValueFrom(api.pagarVisita('ot1', 'EFECTIVO'));
    const req = http.expectOne('/api/v1/ot/ot1/pagar-visita');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ paymentMethod: 'EFECTIVO' });
    req.flush(null);
    await promise;
  });

  it('en modo mock pagarVisita es un no-op sin petición HTTP', async () => {
    config.setUseMocks(true);
    const resultado = await firstValueFrom(api.pagarVisita('ot1', 'TRANSFERENCIA'));
    expect(resultado).toBeUndefined();
    http.verify();
  });

  it('registrarCliente hace POST /api/v1/clientes', async () => {
    const promise = firstValueFrom(
      api.registrarCliente({
        name: 'Ana',
        email: 'a@x.co',
        password: 'p',
        clientType: 'B2C',
        street: 'calle 1',
        city: 'Cúcuta',
        acceptsDataPolicy: true,
      }),
    );
    const req = http.expectOne('/api/v1/clientes');
    expect(req.request.method).toBe('POST');
    req.flush({
      id: 'cl1',
      usuarioId: 1,
      nombre: 'Ana',
      correo: 'a@x.co',
      telefono: null,
      fotoUrl: null,
      tipoCliente: 'B2C',
      direccion: { calle: 'calle 1', ciudad: 'Cúcuta', barrio: null, ubicacion: null },
      activo: true,
    });
    expect((await promise).id).toBe('cl1');
  });

  it('crearMiPerfil hace POST /api/v1/clientes/perfil con el cuerpo del segundo perfil', async () => {
    const promise = firstValueFrom(
      api.crearMiPerfil({ clientType: 'B2C', street: 'calle 1', city: 'Cúcuta', neighborhood: 'Centro' }),
    );
    const req = http.expectOne('/api/v1/clientes/perfil');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      clientType: 'B2C',
      street: 'calle 1',
      city: 'Cúcuta',
      neighborhood: 'Centro',
    });
    // El rol NO viaja en el cuerpo: lo aplica el servidor desde el tipo de perfil.
    expect(req.request.body).not.toHaveProperty('rol');
    req.flush({
      id: 'cl2',
      usuarioId: 3,
      nombre: 'Ana',
      correo: 'a@x.co',
      telefono: null,
      fotoUrl: null,
      tipoCliente: 'B2C',
      direccion: { calle: 'calle 1', ciudad: 'Cúcuta', barrio: 'Centro', ubicacion: null },
      activo: true,
    });
    expect((await promise).id).toBe('cl2');
  });

  it('crearMiPerfil en modo mock resuelve sin petición HTTP', async () => {
    config.setUseMocks(true);
    const creado = await firstValueFrom(
      api.crearMiPerfil({ clientType: 'B2B', street: 'av 2', city: 'Bogotá' }),
    );
    expect(creado.id).toContain('cliente-mock-');
    expect(creado.tipoCliente).toBe('B2B');
    expect(creado.direccion.ciudad).toBe('Bogotá');
    http.verify();
  });

  it('crearMiPerfil en modo mock devuelve un token de reemplazo decodificable', async () => {
    config.setUseMocks(true);
    const creado = await firstValueFrom(
      api.crearMiPerfil({ clientType: 'B2C', street: 'calle 1', city: 'Cúcuta' }),
    );

    expect(creado.token).toBeTruthy();
    const payload = JSON.parse(atob((creado.token as string).split('.')[1])) as Record<string, unknown>;
    expect(payload['roles']).toContain('CLIENTE');
    expect(payload).toMatchObject({
      sub: expect.anything(),
      correo: expect.any(String),
      ver: expect.any(Number),
      iat: expect.any(Number),
      exp: expect.any(Number),
    });
    http.verify();
  });

  it('crearMiPerfil en modo mock conserva el nombre y el id de la sesión al adoptar el token', async () => {
    config.setUseMocks(true);
    // Sesión vigente del técnico demo: `setCurrentUser` emite el token simulado
    // con `nombre` e `id`, igual que el login del mock.
    const auth = TestBed.inject(AuthService);
    auth.setCurrentUser({
      id: 6,
      nombre: 'Juan Pérez',
      correo: 'juan.tecnico@coldday.com.co',
      rol: 'TECNICO',
      habeasDataAceptado: true,
      activo: true,
    });

    const creado = await firstValueFrom(
      api.crearMiPerfil({ clientType: 'B2C', street: 'calle 1', city: 'Cúcuta' }),
    );
    const sesion = auth.adoptarToken(creado.token as string);

    // `nombreDeSesion` lee el claim `nombre`: el mock no puede degradarlo a vacío.
    expect(sesion.nombre).toBe('Juan Pérez');
    expect(sesion.id).toBe(6);
    expect([...auth.userRoles()].sort()).toEqual(['CLIENTE', 'TECNICO']);
    http.verify();
  });

  it('actualizarUbicacion hace PUT /api/v1/clientes/me/ubicacion', async () => {
    const promise = firstValueFrom(api.actualizarUbicacion({ latitude: 1, longitude: 2 }));
    const req = http.expectOne('/api/v1/clientes/me/ubicacion');
    expect(req.request.method).toBe('PUT');
    req.flush(null);
    await promise;
  });

  it('abrirDisputa traduce la respuesta', async () => {
    const promise = firstValueFrom(api.abrirDisputa('ot1', 'cobro excesivo'));
    const req = http.expectOne('/api/v1/disputas/ot/ot1');
    expect(req.request.body).toEqual({ reason: 'cobro excesivo' });
    req.flush({
      id: 'd1',
      otId: 'ot1',
      motivo: 'cobro excesivo',
      estado: 'ABIERTA',
      resolucion: null,
      creadaEn: '2026-01-01T00:00:00',
      resueltaEn: null,
      clienteNombre: 'Ana',
      tecnicoNombre: null,
    });
    expect((await promise).estado).toBe('ABIERTA');
  });

  it('en modo mock registrarCliente y abrirDisputa devuelven datos simulados', async () => {
    config.setUseMocks(true);
    const cliente = await firstValueFrom(
      api.registrarCliente({
        name: 'Ana',
        email: 'a@x.co',
        password: 'p',
        clientType: 'B2C',
        street: 'calle 1',
        city: 'Cúcuta',
        acceptsDataPolicy: true,
      }),
    );
    expect(cliente.id).toContain('cliente-mock-');

    const disputa = await firstValueFrom(api.abrirDisputa('ot1', 'motivo'));
    expect(disputa.id).toContain('disputa-mock-');
    expect(disputa.estado).toBe('ABIERTA');
  });
});
