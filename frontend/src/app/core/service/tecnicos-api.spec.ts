import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { TecnicosApi } from './tecnicos-api';
import { ApiConfig } from './api.config';
import { MockDbService } from './mock-db.service';
import { TokenStorageService } from './token-storage.service';
import { OtApiResponse } from '../models/backend.dto';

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

describe('TecnicosApi', () => {
  let api: TecnicosApi;
  let config: ApiConfig;
  let http: HttpTestingController;

  beforeEach(() => {
    window.localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(TecnicosApi);
    config = TestBed.inject(ApiConfig);
    http = TestBed.inject(HttpTestingController);
    config.setUseMocks(false);
  });

  afterEach(() => http.verify());

  it('registrar hace POST /api/v1/tecnicos', async () => {
    const promise = firstValueFrom(
      api.registrar({
        name: 'Juan',
        email: 'j@x.co',
        password: 'p',
        idNumber: '123',
        serviceCategories: ['REFRIGERACION'],
        acceptsDataPolicy: true,
      }),
    );
    const req = http.expectOne('/api/v1/tecnicos');
    expect(req.request.method).toBe('POST');
    req.flush({ id: 't1', nombre: 'Juan' });
    expect((await promise).id).toBe('t1');
  });

  it('crearMiPerfil hace POST /api/v1/tecnicos/perfil con el cuerpo del segundo perfil', async () => {
    const promise = firstValueFrom(
      api.crearMiPerfil({
        idNumber: '1098765001',
        serviceCategories: ['REFRIGERACION'],
        certifications: [],
      }),
    );
    const req = http.expectOne('/api/v1/tecnicos/perfil');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      idNumber: '1098765001',
      serviceCategories: ['REFRIGERACION'],
      certifications: [],
    });
    // El rol NO viaja en el cuerpo: lo aplica el servidor desde el tipo de perfil.
    expect(req.request.body).not.toHaveProperty('rol');
    req.flush({
      id: 't9',
      usuarioId: 3,
      nombre: 'Ana',
      correo: 'a@x.co',
      telefono: null,
      numeroIdentificacion: '1098765001',
      fotoUrl: null,
      categoriasServicio: ['REFRIGERACION'],
      estadoOperativo: 'DISPONIBLE',
      estadoValidacion: 'PENDIENTE',
      motivoRechazoValidacion: null,
      certificaciones: [],
      activo: true,
      ubicacion: null,
      ubicacionActualizadaEn: null,
    });
    expect((await promise).id).toBe('t9');
  });

  it('crearMiPerfil en modo mock resuelve sin petición HTTP', async () => {
    config.setUseMocks(true);
    const creado = await firstValueFrom(
      api.crearMiPerfil({ idNumber: '999', serviceCategories: ['LAVADORAS'] }),
    );
    expect(creado.numeroIdentificacion).toBe('999');
    expect(creado.categoriasServicio).toEqual(['LAVADORAS']);
    expect(creado.estadoValidacion).toBe('PENDIENTE');
    http.verify();
  });

  it('crearMiPerfil en modo mock devuelve un token con TECNICO sumado y la identidad intacta', async () => {
    config.setUseMocks(true);
    const storage = TestBed.inject(TokenStorageService);
    // Sesión vigente de una clienta que adquiere el segundo perfil.
    storage.saveToken(
      storage.createMockJwt({
        id: 3,
        nombre: 'María Gómez',
        correo: 'maria.gomez@gmail.com',
        rol: 'CLIENTE',
        roles: ['CLIENTE'],
      }),
    );

    const creado = await firstValueFrom(
      api.crearMiPerfil({ idNumber: '999', serviceCategories: ['LAVADORAS'] }),
    );

    expect(creado.token).toBeTruthy();
    // El token se adopta sin logout: debe traer el rol nuevo y no perder a la persona.
    storage.saveToken(creado.token as string);
    const decoded = storage.getDecodedToken();
    expect(decoded?.roles).toEqual(['CLIENTE', 'TECNICO']);
    expect(decoded?.rol).toBe('CLIENTE');
    expect(decoded?.nombre).toBe('María Gómez');
    expect(decoded?.id).toBe(3);
    http.verify();
  });

  it('getMisOts traduce la lista', async () => {
    const promise = firstValueFrom(api.getMisOts());
    http.expectOne('/api/v1/tecnicos/me/ots').flush([otDto()]);
    expect((await promise)[0].id).toBe('ot1');
  });

  it('getMisDocumentos traduce documentos', async () => {
    const promise = firstValueFrom(api.getMisDocumentos());
    http.expectOne('/api/v1/tecnicos/me/documentos').flush([
      { id: 1, tecnicoId: { valor: 't1' }, tipo: 'CEDULA', fechaExpedicion: '2024-01-01', fechaVencimiento: null, vigente: true },
    ]);
    const docs = await promise;
    expect(docs[0].id).toBe('1');
    expect(docs[0].semaforo).toBe('VERDE');
  });

  it('getTecnicosCercanos envía lat, lng, radioKm y categoria', async () => {
    const promise = firstValueFrom(api.getTecnicosCercanos({ latitud: 4.6, longitud: -74.1 }, 8, 'REFRIGERACION'));
    const req = http.expectOne((r) => r.url === '/api/v1/tecnicos/cercanos');
    expect(req.request.params.get('lat')).toBe('4.6');
    expect(req.request.params.get('lng')).toBe('-74.1');
    expect(req.request.params.get('radioKm')).toBe('8');
    expect(req.request.params.get('categoria')).toBe('REFRIGERACION');
    req.flush([
      {
        id: 't1',
        nombre: 'Juan',
        telefono: null,
        fotoUrl: null,
        categoriasServicio: ['REFRIGERACION'],
        distanciaKm: 2,
        latitud: 4.6,
        longitud: -74.1,
        disponible: true,
      },
    ]);
    expect((await promise)[0].especialidad).toBe('REFRIGERACION');
  });

  it('getTecnicosCercanos omite categoria si no viene', async () => {
    const promise = firstValueFrom(api.getTecnicosCercanos({ latitud: 1, longitud: 2 }, 5));
    const req = http.expectOne((r) => r.url === '/api/v1/tecnicos/cercanos');
    expect(req.request.params.has('categoria')).toBe(false);
    req.flush([]);
    expect(await promise).toEqual([]);
  });

  it('getTecnicos traduce la lista', async () => {
    const promise = firstValueFrom(api.getTecnicos());
    http.expectOne('/api/v1/tecnicos').flush([
      {
        id: 't1',
        usuarioId: 6,
        nombre: 'Juan',
        correo: 'j@x.co',
        telefono: null,
        numeroIdentificacion: '123',
        fotoUrl: null,
        categoriasServicio: ['REFRIGERACION'],
        estadoOperativo: 'DISPONIBLE',
        estadoValidacion: 'APROBADO',
        motivoRechazoValidacion: null,
        certificaciones: [],
        activo: true,
      },
    ]);
    expect((await promise)[0].nombre).toBe('Juan');
  });

  it('getMiPerfil hace GET /api/v1/tecnicos/me y traduce la respuesta', async () => {
    const promise = firstValueFrom(api.getMiPerfil());
    const req = http.expectOne('/api/v1/tecnicos/me');
    expect(req.request.method).toBe('GET');
    req.flush({
      id: 't1',
      usuarioId: 6,
      nombre: 'Juan',
      correo: 'j@x.co',
      telefono: null,
      numeroIdentificacion: '123',
      fotoUrl: null,
      categoriasServicio: ['REFRIGERACION'],
      estadoOperativo: 'DISPONIBLE',
      estadoValidacion: 'APROBADO',
      motivoRechazoValidacion: null,
      certificaciones: [],
      activo: true,
    });
    expect((await promise).id).toBe('t1');
  });

  it('getOfertasParaTecnico hace UNA sola petición y mapea la OT anidada', async () => {
    const promise = firstValueFrom(api.getOfertasParaTecnico('TEC-001'));
    const req = http.expectOne('/api/v1/tecnicos/me/ofertas');
    expect(req.request.method).toBe('GET');
    req.flush([
      {
        id: 'of1',
        otId: 'ot1',
        tecnicoId: 'TEC-001',
        radioKm: 10,
        estado: 'PENDIENTE',
        creadaEn: '2026-01-01T00:00:00',
        expiraEn: new Date(Date.now() + 60_000).toISOString(),
        ot: {
          id: 'ot1',
          estado: 'BUSCANDO_TECNICO',
          categoriaServicio: 'REFRIGERACION',
          descripcionFalla: 'no enfría',
          direccion: 'calle 1',
          clienteNombre: 'Ana',
          latitud: 4.6,
          longitud: -74.1,
        },
      },
    ]);
    const ofertas = await promise;
    expect(ofertas[0].otId).toBe('ot1');
    expect(ofertas[0].ot.id).toBe('ot1');
    expect(ofertas[0].ot.categoriaServicio).toBe('REFRIGERACION');
    expect(ofertas[0].ot.clienteNombre).toBe('Ana');
    // Guarda de regresión: quien sostiene una oferta PENDIENTE no es
    // participante de la OT, así que NUNCA se consulta GET /api/v1/ot/{id}
    // (devolvía 403 y tumbaba toda la lista).
    http.expectNone((r) => r.url.startsWith('/api/v1/ot/'));
  });

  it('getOfertasParaTecnico descarta la oferta sin orden en vez de romper la lista', async () => {
    const promise = firstValueFrom(api.getOfertasParaTecnico('TEC-001'));
    const base = {
      tecnicoId: 'TEC-001',
      radioKm: 10,
      estado: 'PENDIENTE',
      creadaEn: '2026-01-01T00:00:00',
      expiraEn: new Date(Date.now() + 60_000).toISOString(),
    };
    http.expectOne('/api/v1/tecnicos/me/ofertas').flush([
      // Rama defensiva del backend: la oferta existe pero su orden no se pudo
      // resolver. Leer `ot.id` acá tumbaría TODA la lista.
      { ...base, id: 'sin-orden', otId: 'ot-x', ot: null },
      {
        ...base,
        id: 'con-orden',
        otId: 'ot1',
        ot: {
          id: 'ot1',
          estado: 'BUSCANDO_TECNICO',
          categoriaServicio: 'REFRIGERACION',
          descripcionFalla: 'no enfría',
          direccion: 'calle 1',
          clienteNombre: 'Ana',
          latitud: 4.6,
          longitud: -74.1,
        },
      },
    ]);

    const ofertas = await promise;
    expect(ofertas.map((o) => o.id)).toEqual(['con-orden']);
    expect(ofertas[0].ot.id).toBe('ot1');
  });

  it('getOfertasParaTecnico no consulta OTs si no hay ofertas', async () => {
    const promise = firstValueFrom(api.getOfertasParaTecnico('TEC-001'));
    http.expectOne('/api/v1/tecnicos/me/ofertas').flush([]);
    expect(await promise).toEqual([]);
  });

  it('aceptarOferta devuelve true', async () => {
    const promise = firstValueFrom(api.aceptarOferta('of1', 'TEC-001'));
    const req = http.expectOne('/api/v1/ofertas/of1/aceptar');
    expect(req.request.method).toBe('POST');
    req.flush(otDto());
    expect(await promise).toBe(true);
  });

  it('aceptarOt lanza en modo real (pendiente backend)', async () => {
    await expect(firstValueFrom(api.aceptarOt('ot1', 'TEC-001'))).rejects.toThrow('Pendiente en el backend');
  });

  it('cambiarEstadoOperativo hace PUT /api/v1/tecnicos/me/estado y delega el alias', async () => {
    const promise = firstValueFrom(api.cambiarEstadoOperativo('OCUPADO'));
    const req = http.expectOne('/api/v1/tecnicos/me/estado');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ operationalStatus: 'OCUPADO' });
    req.flush({});
    expect(await promise).toBe(true);

    const alias = firstValueFrom(api.actualizarEstadoOperativo('DISPONIBLE'));
    http.expectOne('/api/v1/tecnicos/me/estado').flush({});
    expect(await alias).toBe(true);
  });

  it('actualizarMisEspecialidades hace PUT /api/v1/tecnicos/me/perfil con el cuerpo exacto', async () => {
    const promise = firstValueFrom(api.actualizarMisEspecialidades(['REFRIGERACION', 'ELECTRICIDAD']));
    const req = http.expectOne('/api/v1/tecnicos/me/perfil');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ serviceCategories: ['REFRIGERACION', 'ELECTRICIDAD'] });
    req.flush({
      id: 't1',
      usuarioId: 6,
      nombre: 'Juan',
      correo: 'j@x.co',
      telefono: null,
      numeroIdentificacion: '123',
      fotoUrl: null,
      categoriasServicio: ['REFRIGERACION', 'ELECTRICIDAD'],
      estadoOperativo: 'DISPONIBLE',
      estadoValidacion: 'APROBADO',
      motivoRechazoValidacion: null,
      certificaciones: [],
      activo: true,
      ubicacion: null,
      ubicacionActualizadaEn: null,
    });
    const tecnico = await promise;
    expect(tecnico.id).toBe('t1');
    expect(tecnico.categoriasServicio).toEqual(['REFRIGERACION', 'ELECTRICIDAD']);
  });

  it('actualizarMisEspecialidades en modo mock muta el técnico en sesión', async () => {
    config.setUseMocks(true);
    const mockDb = TestBed.inject(MockDbService);
    const actualizado = await firstValueFrom(api.actualizarMisEspecialidades(['LAVADORAS']));
    expect(actualizado.categoriasServicio).toEqual(['LAVADORAS']);
    expect(mockDb.tecnicos().find(t => t.id === 'TEC-001')?.categoriasServicio).toEqual([
      'LAVADORAS',
    ]);
  });

  it('llegarADomicilio hace POST /api/v1/ot/{id}/llegada sin cuerpo', async () => {
    const promise = firstValueFrom(api.llegarADomicilio('ot1'));
    const req = http.expectOne('/api/v1/ot/ot1/llegada');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeNull();
    req.flush(null);
    await promise;
  });

  it('llegarADomicilio en modo mock avanza la OT a EN_DIAGNOSTICO', async () => {
    config.setUseMocks(true);
    const mockDb = TestBed.inject(MockDbService);
    const otId = mockDb.ordenesTrabajo()[0].id;
    await firstValueFrom(api.llegarADomicilio(otId));
    expect(mockDb.ordenesTrabajo().find(o => o.id === otId)?.estado).toBe('EN_DIAGNOSTICO');
  });

  it('completarPresupuesto hace POST /ot/{id}/presupuesto/repuestos con los repuestos propios', async () => {
    const promise = firstValueFrom(api.completarPresupuesto('ot1', 5000));
    const req = http.expectOne('/api/v1/ot/ot1/presupuesto/repuestos');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ repuestosPropios: 5000 });
    req.flush(null);
    await promise;
  });

  it('registrarDiagnostico, finalizarServicio y subirDocumento usan sus endpoints', async () => {
    const diag = firstValueFrom(api.registrarDiagnostico('ot1', { fallaDetectada: 'x' }));
    const diagReq = http.expectOne('/api/v1/ot/ot1/diagnostico');
    expect(diagReq.request.body).toMatchObject({ detectedFault: 'x', laborCost: 0, partsCost: 0 });
    diagReq.flush(null);
    await diag;

    const fin = firstValueFrom(api.finalizarServicio('ot1', 'EFECTIVO'));
    const finReq = http.expectOne('/api/v1/ot/ot1/finalizar');
    expect(finReq.request.body).toEqual({ paymentMethod: 'EFECTIVO' });
    finReq.flush(null);
    await fin;

    const doc = firstValueFrom(api.subirDocumento('TEC-001', 'CEDULA', 'url', '2025-01-01', '2027-01-01'));
    const docReq = http.expectOne('/api/v1/tecnicos/TEC-001/documentos');
    expect(docReq.request.body).toEqual({ type: 'CEDULA', issueDate: '2025-01-01', expiryDate: '2027-01-01' });
    docReq.flush({ id: 1, tecnicoId: { valor: 'TEC-001' }, tipo: 'CEDULA', fechaExpedicion: '2025-01-01', fechaVencimiento: null, vigente: true });
    expect(await doc).toBeUndefined();
  });

  it('getInsumosOt hace GET /api/v1/ot/{id}/insumos y traduce el listado', async () => {
    const promise = firstValueFrom(api.getInsumosOt('ot1'));
    const req = http.expectOne('/api/v1/ot/ot1/insumos');
    expect(req.request.method).toBe('GET');
    req.flush([
      {
        id: 'req-1',
        otId: 'ot1',
        tecnicoId: 'TEC-001',
        estado: 'SOLICITADO',
        observaciones: 'Entrega en sitio',
        items: [{ descripcion: 'Capacitor 45uF', cantidad: 2 }],
        creadaEn: '2026-10-26T10:00:00Z',
        expiraEn: '2026-10-26T10:15:00Z',
        resueltaEn: null,
      },
      {
        id: 'req-2',
        otId: 'ot1',
        tecnicoId: 'TEC-001',
        estado: 'SIN_PROVEEDOR',
        observaciones: null,
        items: [{ descripcion: 'Bomba de drenaje', cantidad: 1 }],
        creadaEn: '2026-10-25T10:00:00Z',
        expiraEn: null,
        resueltaEn: '2026-10-25T10:15:00Z',
      },
    ]);
    const requerimientos = await promise;
    expect(requerimientos).toHaveLength(2);
    expect(requerimientos[0].estado).toBe('SOLICITADO');
    expect(requerimientos[0].items).toEqual([{ descripcion: 'Capacitor 45uF', cantidad: 2 }]);
    // El wire trae null: el modelo de vista usa undefined para mantener la
    // misma forma que el resto de la app.
    expect(requerimientos[0].resueltaEn).toBeUndefined();
    expect(requerimientos[1].observaciones).toBeUndefined();
  });

  it('getInsumosOt en modo mock trae los requerimientos de la OT, newest first', async () => {
    config.setUseMocks(true);
    const requerimientos = await firstValueFrom(api.getInsumosOt('OT-2026-002'));
    // Seed: la OT-2026-002 tiene el requerimiento REQ-INSUMO-001.
    expect(requerimientos).toHaveLength(1);
    expect(requerimientos[0].id).toBe('REQ-INSUMO-001');
  });

  it('solicitarInsumos hace POST con el body normalizado y mapea el 201', async () => {
    const promise = firstValueFrom(
      api.solicitarInsumos('ot1', {
        observaciones: '  Entrega en sitio  ',
        insumos: [{ descripcion: '  Capacitor 45uF  ', cantidad: 1 }],
      }),
    );
    const req = http.expectOne('/api/v1/ot/ot1/insumos');
    expect(req.request.method).toBe('POST');
    // Textos recortados y observaciones null cuando viene vacía: el backend
    // exige al menos un insumo (@NotEmpty → 400), ese gate vive en la página.
    expect(req.request.body).toEqual({
      notes: 'Entrega en sitio',
      supplies: [{ description: 'Capacitor 45uF', quantity: 1 }],
    });
    req.flush({
      id: 'req-nuevo',
      otId: 'ot1',
      tecnicoId: 'TEC-001',
      estado: 'SOLICITADO',
      observaciones: null,
      items: [{ descripcion: 'Capacitor 45uF', cantidad: 1 }],
      creadaEn: '2026-10-26T10:30:00Z',
      expiraEn: '2026-10-26T10:45:00Z',
      resueltaEn: null,
    });
    const requerimiento = await promise;
    expect(requerimiento.id).toBe('req-nuevo');
    expect(requerimiento.estado).toBe('SOLICITADO');
  });

  it('solicitarInsumos en modo mock añade el requerimiento y GET-after-POST lo entrega', async () => {
    config.setUseMocks(true);
    const creado = await firstValueFrom(
      api.solicitarInsumos('OT-2026-002', {
        insumos: [{ descripcion: 'Compresor 1/2HP', cantidad: 1 }],
      }),
    );
    expect(creado.estado).toBe('SOLICITADO');
    expect(creado.otId).toBe('OT-2026-002');

    const historial = await firstValueFrom(api.getInsumosOt('OT-2026-002'));
    expect(historial.map((r) => r.otId)).toEqual(['OT-2026-002', 'OT-2026-002']);
    // Newest first: el recién creado va al frente.
    expect(historial[0].id).toBe(creado.id);
  });

  it('solicitarInsumos en modo mock rechaza la solicitud sin líneas (400)', async () => {
    config.setUseMocks(true);
    await expect(
      firstValueFrom(api.solicitarInsumos('OT-2026-002', { insumos: [] })),
    ).rejects.toMatchObject({ status: 400 });
  });

  it('actualizarUbicacion hace PUT /api/v1/tecnicos/me/ubicacion', async () => {
    const promise = firstValueFrom(api.actualizarUbicacion({ latitude: 1, longitude: 2 }));
    const req = http.expectOne('/api/v1/tecnicos/me/ubicacion');
    expect(req.request.method).toBe('PUT');
    req.flush(null);
    await promise;
  });

  it('en modo mock resuelve ofertas y estado del técnico', async () => {
    config.setUseMocks(true);
    const mockDb = TestBed.inject(MockDbService);
    expect(await firstValueFrom(api.getMisOts())).toEqual([]);
    expect(await firstValueFrom(api.getTecnicos())).toEqual(mockDb.tecnicos());

    const ofertas = await firstValueFrom(api.getOfertasParaTecnico('TEC-001'));
    expect(ofertas.length).toBeGreaterThan(0);

    const ok = await firstValueFrom(api.cambiarEstadoOperativo('OCUPADO'));
    expect(ok).toBe(true);
  });

  it('cambiarProveedorInsumo hace POST /api/v1/insumos/{id}/cambiar-proveedor', async () => {
    config.setUseMocks(false);
    const promise = firstValueFrom(api.cambiarProveedorInsumo('REQ-1'));
    const req = http.expectOne('/api/v1/insumos/REQ-1/cambiar-proveedor');
    expect(req.request.method).toBe('POST');
    req.flush({
      id: 'REQ-1',
      otId: 'ot1',
      tecnicoId: 'TEC-001',
      estado: 'SOLICITADO',
      observaciones: null,
      items: [],
      etaMinutos: null,
    });
    const reabierto = await promise;
    expect(reabierto.estado).toBe('SOLICITADO');
    expect(reabierto.etaMinutos).toBeUndefined();
  });

  it('en modo mock cambiar de proveedor reabre el pedido y deja el incumplimiento', async () => {
    config.setUseMocks(true);
    const mockDb = TestBed.inject(MockDbService);
    const oferta = mockDb.solicitudesProveedor()[0];
    const id = oferta.requerimiento!.id;
    mockDb.solicitudesProveedor.update((lista) =>
      lista.map((o) =>
        o.id === oferta.id
          ? {
              ...o,
              estado: 'ACEPTADA' as const,
              requerimiento: {
                ...o.requerimiento!,
                estado: 'ASIGNADO' as const,
                etaMinutos: 30,
                aceptadaEn: '2026-01-01T00:00:00Z',
              },
            }
          : o,
      ),
    );

    const reabierto = await firstValueFrom(api.cambiarProveedorInsumo(id));

    expect(reabierto.estado).toBe('SOLICITADO');
    expect(reabierto.etaMinutos).toBeUndefined();
    expect(mockDb.solicitudesProveedor()[0].estado).toBe('REEMPLAZADA');
    expect(mockDb.incumplimientos()[0].etaMinutos).toBe(30);
  });

  it('getArchivoDocumento pide el enlace temporal del archivo de un documento', async () => {
    const promise = firstValueFrom(api.getArchivoDocumento('t1', '7'));
    http.expectOne('/api/v1/tecnicos/t1/documentos/7/archivo')
      .flush({ url: 'https://bucket.test/a.pdf?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' });
    expect(await promise).toEqual({ url: 'https://bucket.test/a.pdf?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' });
  });

  it('getArchivoDocumento falla de forma controlada en modo demo (sin archivos)', async () => {
    config.setUseMocks(true);
    await expect(firstValueFrom(api.getArchivoDocumento('t1', '7'))).rejects.toThrow();
  });

  it('declararDocumento crea el documento y devuelve su id (hace falta para adjuntarle el archivo)', async () => {
    const promise = firstValueFrom(api.declararDocumento('t1', 'CEDULA', '2024-01-01', '2030-01-01'));
    const req = http.expectOne('/api/v1/tecnicos/t1/documentos');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ type: 'CEDULA', issueDate: '2024-01-01', expiryDate: '2030-01-01' });
    req.flush({ id: 9, tecnicoId: 't1', tipo: 'CEDULA', fechaExpedicion: '2024-01-01', fechaVencimiento: '2030-01-01', vigente: true });
    expect(await promise).toMatchObject({ id: '9', tipo: 'CEDULA', tieneArchivo: false });
  });

  it('subirArchivoDocumento envía el archivo como multipart y traduce la respuesta', async () => {
    const archivo = new File([new Uint8Array([37, 80, 68, 70])], 'cedula.pdf', { type: 'application/pdf' });
    const promise = firstValueFrom(api.subirArchivoDocumento('9', archivo));
    const req = http.expectOne('/api/v1/tecnicos/me/documentos/9/archivo');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeInstanceOf(FormData);
    expect((req.request.body as FormData).get('archivo')).toBe(archivo);
    // El navegador fija el Content-Type con su boundary: poner uno a mano rompe la subida.
    expect(req.request.headers.has('Content-Type')).toBe(false);
    req.flush({ id: 9, tecnicoId: 't1', tipo: 'CEDULA', fechaExpedicion: '2024-01-01', fechaVencimiento: null, vigente: true, tieneArchivo: true });
    expect(await promise).toMatchObject({ id: '9', tieneArchivo: true });
  });

  it('subirArchivoDocumento en modo demo responde con el documento ya con archivo', async () => {
    config.setUseMocks(true);
    const archivo = new File(['x'], 'cedula.pdf', { type: 'application/pdf' });
    expect(await firstValueFrom(api.subirArchivoDocumento('9', archivo))).toMatchObject({ id: '9', tieneArchivo: true });
  });

  it('getMiArchivoDocumento pide el enlace temporal del archivo de un documento propio', async () => {
    const promise = firstValueFrom(api.getMiArchivoDocumento('9'));
    const req = http.expectOne('/api/v1/tecnicos/me/documentos/9/archivo');
    expect(req.request.method).toBe('GET');
    req.flush({ url: 'https://bucket.test/a.pdf?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' });
    expect((await promise).url).toContain('X-Amz-Expires=300');
  });

  it('getMiArchivoDocumento falla de forma controlada en modo demo (sin archivos)', async () => {
    config.setUseMocks(true);
    await expect(firstValueFrom(api.getMiArchivoDocumento('9'))).rejects.toThrow();
  });
});
