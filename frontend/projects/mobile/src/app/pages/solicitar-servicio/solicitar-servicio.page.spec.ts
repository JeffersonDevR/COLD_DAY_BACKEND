import { By } from '@angular/platform-browser';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideIonicAngular } from '@ionic/angular';
import { provideRouter, Router } from '@angular/router';
import { WritableSignal } from '@angular/core';
import { FormGroup } from '@angular/forms';
import { Observable, Subject, of, throwError } from 'rxjs';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { MENSAJE_PERFIL_CLIENTE_YA_EXISTE } from '@core/errorStatus/perfil-cliente';
import { CategoriaServicio, OtResponse, Point } from '@core/models/common.models';
import { AuthService } from '@core/service/auth.service';
import { ClientesApi } from '@core/service/clientes-api';
import { MobileGeolocationService } from '../../core/geolocation-native';
import { MapaConfigService } from '@core/service/mapa-config.service';
import { MapsApi } from '@core/service/maps-api';
import { SolicitudDraftService } from '@core/service/solicitud-draft.service';
import { MobileToastService } from '../../core/toast.service';
import { SolicitarServicioPage } from './solicitar-servicio.page';
import { MAPA_MOTOR } from '@core/maps/mapa-motor.token';
import { MapaPinComponent } from './mapa-pin.component';

const nuevaOt: OtResponse = {
  id: '3fa85f64-5717-4562-b3fc-2c963f66afa6',
  codigo: 'OT-2026-0099',
  categoriaServicio: 'AIRE_ACONDICIONADO',
  descripcionFalla: 'x',
  estado: 'BUSCANDO_TECNICO',
  auxiliaresRequeridos: 0,
};

const PUNTO_GEOCODIFICADO: Point = { latitud: 7.89, longitud: -72.5 };
const PUNTO_GPS: Point = { latitud: 7.9, longitud: -72.49 };

interface SolicitarInternals {
  readonly categoria: WritableSignal<CategoriaServicio>;
  readonly coordenadas: WritableSignal<Point | null>;
  readonly loading: WritableSignal<boolean>;
  readonly geocodificando: WritableSignal<boolean>;
  readonly faltoPerfilCliente: WritableSignal<boolean>;
  readonly creandoPerfil: WritableSignal<boolean>;
  readonly errorCrearPerfil: WritableSignal<string | null>;
  readonly perfilYaExistia: WritableSignal<boolean>;
  readonly solicitudForm: FormGroup;
  readonly perfilForm: FormGroup;
  readonly paso: WritableSignal<1 | 2 | 3>;
  setCategoria(categoria: CategoriaServicio): void;
  geocodificar(): void;
  usarMiUbicacion(): void;
  enviar(): void;
  crearPerfilYEnviar(): void;
  listoParaEnviar(): boolean;
  puedeContinuarPaso1(): boolean;
  puedeContinuarPaso2(): boolean;
  avanzar(): void;
  irAPaso(paso: 1 | 2 | 3): void;
  atras(): void;
  etiquetaCategoria(): string;
}

/** Motor de mapa que nunca carga Mapbox: los tests no tocan la red. */
const motorMapaStub = {
  nombre: 'stub',
  listo: () => false,
  cargando: () => false,
  cargar: vi.fn(() => Promise.resolve(false)),
  reintentar: vi.fn(() => Promise.resolve(false)),
  crear: vi.fn(),
};

function setup(
  opciones: {
    crearOt?: Observable<OtResponse>;
    crearMiPerfil?: Observable<{ id: string; token?: string }>;
    geocodificar?: Observable<unknown>;
    inversa?: Observable<unknown>;
    posicion?: Observable<Point>;
  } = {},
) {
  const clientesApi = {
    crearOt: vi.fn(() => opciones.crearOt ?? of(nuevaOt)),
    crearMiPerfil: vi.fn(() => opciones.crearMiPerfil ?? of({ id: 'cl-new', token: 'nuevo.jwt' })),
    actualizarUbicacion: vi.fn(() => of(undefined)),
  };
  const mapsApi = {
    geocodificar: vi.fn(
      () =>
        opciones.geocodificar ??
        of({
          direccionFormateada: 'Calle 15 # 3E-28, Los Caobos, Cúcuta',
          latitud: PUNTO_GEOCODIFICADO.latitud,
          longitud: PUNTO_GEOCODIFICADO.longitud,
          placeId: 'p1',
        }),
    ),
    inversa: vi.fn(
      () =>
        opciones.inversa ??
        of({
          direccionFormateada: 'Mi ubicación GPS',
          latitud: PUNTO_GPS.latitud,
          longitud: PUNTO_GPS.longitud,
          placeId: 'p2',
        }),
    ),
  };
  const geolocation = {
    obtenerPosicion: vi.fn(() => opciones.posicion ?? of(PUNTO_GPS)),
  };
  const mapaConfig = {
    cargar: vi.fn(() => Promise.resolve({})),
    radioInicialKm: () => 10,
    centro: () => ({ lat: 7.8939, lng: -72.5078 }),
  };
  const auth = {
    currentUser: () => ({ id: 3, nombre: 'María' }),
    adoptarToken: vi.fn(),
    logout: vi.fn(),
  };
  const toast = { error: vi.fn(), success: vi.fn(), info: vi.fn(), warning: vi.fn() };

  TestBed.configureTestingModule({
    providers: [
      provideIonicAngular(),
      provideRouter([]),
      { provide: ClientesApi, useValue: clientesApi },
      { provide: MapsApi, useValue: mapsApi },
      { provide: MobileGeolocationService, useValue: geolocation },
      { provide: MapaConfigService, useValue: mapaConfig },
      { provide: AuthService, useValue: auth },
      { provide: MobileToastService, useValue: toast },
      { provide: MAPA_MOTOR, useValue: motorMapaStub },
    ],
  });

  const router = TestBed.inject(Router);
  const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  const fixture: ComponentFixture<SolicitarServicioPage> =
    TestBed.createComponent(SolicitarServicioPage);
  fixture.detectChanges();
  const page = fixture.componentInstance as unknown as SolicitarInternals;
  return { fixture, page, clientesApi, mapsApi, geolocation, auth, toast, navigate };
}

/** Formulario válido + punto fijado: el estado mínimo para poder enviar. */
function prepararSolicitud(page: SolicitarInternals): void {
  page.solicitudForm.setValue({
    descripcionFalla: 'El aire mini-split no enfría y gotea agua.',
    direccion: 'Calle 15 # 3E-28',
  });
  page.geocodificar();
}

function estaDeshabilitado(elemento: Element | null): boolean {
  if (!elemento) throw new Error('el elemento no existe');
  return elemento.hasAttribute('disabled') || (elemento as { disabled?: boolean }).disabled === true;
}

function errorPerfilFaltante(): ApiHttpError {
  return new ApiHttpError('No existe un perfil de cliente para el usuario: 3', 404);
}

describe('SolicitarServicioPage móvil', () => {
  beforeEach(() => {
    TestBed.resetTestingModule();
    window.sessionStorage.clear();
  });

  it('arranca en el paso 1, sin dirección ni coordenadas y con el formulario inválido', () => {
    const { fixture, page } = setup();

    expect(page.paso()).toBe(1);
    expect(page.solicitudForm.getRawValue()).toEqual({
      descripcionFalla: '',
      direccion: '',
    });
    expect(page.coordenadas()).toBeNull();
    expect(page.listoParaEnviar()).toBe(false);
    expect(page.puedeContinuarPaso1()).toBe(false);
    expect(
      estaDeshabilitado(fixture.nativeElement.querySelector('[data-testid="continuar-paso"]')),
    ).toBe(true);
  });

  it('no envía con el formulario incompleto', () => {
    const { page, clientesApi } = setup();

    page.enviar();
    expect(clientesApi.crearOt).not.toHaveBeenCalled();

    page.solicitudForm.setValue({ descripcionFalla: 'corto', direccion: 'Calle 15 # 3E-28' });
    page.enviar();
    expect(clientesApi.crearOt).not.toHaveBeenCalled();
  });

  it('no envía aunque el formulario sea válido si falta la ubicación', () => {
    const { page, clientesApi, toast } = setup();
    page.solicitudForm.setValue({
      descripcionFalla: 'El aire mini-split no enfría y gotea agua.',
      direccion: 'Calle 15 # 3E-28',
    });

    page.enviar();

    expect(clientesApi.crearOt).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('Falta la ubicación', expect.any(String));
  });

  it('geocodificar fija las coordenadas y habilita el envío', () => {
    const { fixture, page, mapsApi } = setup();
    page.solicitudForm.setValue({
      descripcionFalla: 'El aire mini-split no enfría y gotea agua.',
      direccion: 'Calle 15 Caobos',
    });
    expect(page.listoParaEnviar()).toBe(false);

    (fixture.nativeElement.querySelector('[data-testid="geocodificar"]') as HTMLElement).click();
    fixture.detectChanges();

    expect(mapsApi.geocodificar).toHaveBeenCalledWith('Calle 15 Caobos');
    expect(page.coordenadas()).toEqual(PUNTO_GEOCODIFICADO);
    expect(page.listoParaEnviar()).toBe(true);
    // La dirección formateada por el backend reemplaza lo tipeado.
    expect(page.solicitudForm.controls['direccion'].value).toContain('Los Caobos');
    expect(fixture.nativeElement.textContent).toContain('Latitud 7.8900');
  });

  it('con menos de 5 caracteres no gasta una geocodificación', () => {
    const { page, mapsApi, toast } = setup();
    page.solicitudForm.controls['direccion'].setValue('Cl 1');

    page.geocodificar();

    expect(mapsApi.geocodificar).not.toHaveBeenCalled();
    expect(toast.info).toHaveBeenCalledWith('Falta la dirección', expect.any(String));
  });

  it('"Usar mi ubicación" toma el GPS y resuelve la dirección por geocodificación inversa', () => {
    const { fixture, page, mapsApi, geolocation, clientesApi } = setup();

    (fixture.nativeElement.querySelector('[data-testid="usar-ubicacion"]') as HTMLElement).click();
    fixture.detectChanges();

    expect(geolocation.obtenerPosicion).toHaveBeenCalled();
    expect(page.coordenadas()).toEqual(PUNTO_GPS);
    expect(mapsApi.inversa).toHaveBeenCalledWith(PUNTO_GPS.latitud, PUNTO_GPS.longitud);
    expect(page.solicitudForm.controls['direccion'].value).toBe('Mi ubicación GPS');
    expect(clientesApi.actualizarUbicacion).toHaveBeenCalledWith({
      latitude: PUNTO_GPS.latitud,
      longitude: PUNTO_GPS.longitud,
    });
  });

  it('si el permiso de ubicación se niega, lo explica junto a la dirección y no fija el punto', () => {
    const { fixture, page } = setup({
      posicion: throwError(() => ({ code: 1 })),
    });

    page.usarMiUbicacion();

    expect(page.coordenadas()).toBeNull();
    fixture.detectChanges();
    const error = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="error-ubicacion"]');
    expect(error?.getAttribute('role')).toBe('alert');
    expect(error?.textContent).toContain('Permiso de ubicación denegado');
    expect(error?.textContent).toContain('Escribe la dirección y toca «Ubicar dirección».');
  });

  it('guarda el borrador y lo restaura al volver a la pantalla', () => {
    const { fixture, page } = setup();
    page.setCategoria('ELECTRICIDAD');
    prepararSolicitud(page);

    const draft = TestBed.inject(SolicitudDraftService).leer();
    expect(draft).toMatchObject({
      categoria: 'ELECTRICIDAD',
      descripcion: 'El aire mini-split no enfría y gotea agua.',
      direccion: 'Calle 15 # 3E-28, Los Caobos, Cúcuta',
      coordenadas: PUNTO_GEOCODIFICADO,
    });
    // Sin foto de evidencia en esta entrega.
    expect(draft?.evidenciaUrl).toBe('');

    fixture.destroy();
    const reabierto = TestBed.createComponent(SolicitarServicioPage);
    reabierto.detectChanges();
    const nueva = reabierto.componentInstance as unknown as SolicitarInternals;

    expect(nueva.categoria()).toBe('ELECTRICIDAD');
    expect(nueva.coordenadas()).toEqual(PUNTO_GEOCODIFICADO);
    expect(nueva.solicitudForm.controls['descripcionFalla'].value).toContain('no enfría');
    expect(nueva.solicitudForm.controls['direccion'].value).toContain('Los Caobos');
    expect(nueva.listoParaEnviar()).toBe(true);
  });

  it('crea la OT con el punto y el aviso cita el código, no el id interno', () => {
    const { page, clientesApi, toast, navigate } = setup();
    prepararSolicitud(page);

    page.enviar();

    expect(clientesApi.crearOt).toHaveBeenCalledWith(
      expect.objectContaining({
        categoriaServicio: 'AIRE_ACONDICIONADO',
        descripcionFalla: 'El aire mini-split no enfría y gotea agua.',
        latitud: PUNTO_GEOCODIFICADO.latitud,
        longitud: PUNTO_GEOCODIFICADO.longitud,
      }),
      '3',
      'María',
    );
    expect(toast.success).toHaveBeenCalledWith(
      'Solicitud creada',
      'OT OT-2026-0099 enviada a técnicos a menos de 10 km',
    );
    expect(toast.success).not.toHaveBeenCalledWith(
      'Solicitud creada',
      expect.stringContaining(nuevaOt.id),
    );
    // A6: al crear la OT el cliente aterriza en su seguimiento.
    expect(navigate).toHaveBeenCalledWith(`/cliente/ot/${nuevaOt.id}`);
    expect(page.loading()).toBe(false);
  });

  it('limpia el borrador solo cuando la OT se crea', () => {
    const { page, clientesApi } = setup({
      crearOt: throwError(() => new ApiHttpError('boom', 500)),
    });
    prepararSolicitud(page);

    page.enviar();

    expect(TestBed.inject(SolicitudDraftService).leer()).not.toBeNull();

    clientesApi.crearOt.mockReturnValue(of(nuevaOt));
    page.enviar();

    expect(TestBed.inject(SolicitudDraftService).leer()).toBeNull();
  });

  it('un fallo de red muestra el copy humano y no navega', () => {
    const { page, toast, navigate } = setup({
      crearOt: throwError(() => new ApiHttpError('boom', 500)),
    });
    prepararSolicitud(page);

    page.enviar();

    expect(toast.error).toHaveBeenCalledWith(
      'No pudimos crear la solicitud',
      'Ocurrió un error en el servidor. Inténtalo de nuevo en unos minutos.',
    );
    expect(navigate).not.toHaveBeenCalled();
  });

  it('no permite un doble envío de la misma OT', () => {
    const pendiente = new Subject<OtResponse>();
    const { page, clientesApi } = setup({ crearOt: pendiente.asObservable() });
    prepararSolicitud(page);

    page.enviar();
    page.enviar();

    expect(clientesApi.crearOt).toHaveBeenCalledTimes(1);
    pendiente.complete();
  });

  describe('alta del perfil de cliente en un toque', () => {
    /** Dispara el 404 de perfil faltante y deja la tarjeta abierta. */
    function abrirTarjeta() {
      const contexto = setup();
      prepararSolicitud(contexto.page);
      contexto.clientesApi.crearOt.mockReturnValueOnce(throwError(() => errorPerfilFaltante()));
      contexto.page.enviar();
      contexto.fixture.detectChanges();
      return contexto;
    }

    function tarjeta(fixture: ComponentFixture<SolicitarServicioPage>): HTMLElement | null {
      return fixture.nativeElement.querySelector('[data-testid="aviso-perfil-cliente"]');
    }

    it('la tarjeta aparece con la dirección y la ciudad ya cargadas, sin crear nada', () => {
      const { fixture, page, clientesApi, toast } = abrirTarjeta();

      expect(page.faltoPerfilCliente()).toBe(true);
      expect(tarjeta(fixture)).not.toBeNull();
      expect(page.perfilForm.getRawValue()).toMatchObject({
        tipoCliente: 'B2C',
        calle: 'Calle 15 # 3E-28, Los Caobos, Cúcuta',
        ciudad: 'Cúcuta',
      });
      // El 404 de perfil no se anuncia con un toast genérico: tiene su tarjeta.
      expect(toast.error).not.toHaveBeenCalled();
      // El tap es el consentimiento.
      expect(clientesApi.crearMiPerfil).not.toHaveBeenCalled();
    });

    it('el tap crea el perfil, adopta el token y reintenta la misma OT', () => {
      const { fixture, page, clientesApi, auth, navigate } = abrirTarjeta();
      const boton = fixture.nativeElement.querySelector(
        '[data-testid="crear-perfil-y-enviar"]',
      ) as HTMLElement;

      boton.click();
      fixture.detectChanges();

      expect(clientesApi.crearMiPerfil).toHaveBeenCalledWith({
        clientType: 'B2C',
        street: 'Calle 15 # 3E-28, Los Caobos, Cúcuta',
        city: 'Cúcuta',
        neighborhood: undefined,
        location: PUNTO_GEOCODIFICADO,
      });
      expect(auth.adoptarToken).toHaveBeenCalledWith('nuevo.jwt');
      expect(clientesApi.crearOt).toHaveBeenCalledTimes(2);
      expect(page.faltoPerfilCliente()).toBe(false);
      expect(TestBed.inject(SolicitudDraftService).leer()).toBeNull();
      expect(navigate).toHaveBeenCalledWith(`/cliente/ot/${nuevaOt.id}`);
    });

    it('la dirección corregida en la tarjeta también se usa en la OT reintentada', () => {
      const { fixture, page, clientesApi } = abrirTarjeta();
      page.perfilForm.controls['calle'].setValue('Calle 10 # 4-20, Centro');

      (
        fixture.nativeElement.querySelector('[data-testid="crear-perfil-y-enviar"]') as HTMLElement
      ).click();

      expect(clientesApi.crearMiPerfil).toHaveBeenCalledWith(
        expect.objectContaining({ street: 'Calle 10 # 4-20, Centro' }),
      );
      const reintento = (clientesApi.crearOt.mock.calls[1] as unknown[])[0] as Record<
        string,
        unknown
      >;
      expect(reintento).toEqual(expect.objectContaining({ direccion: 'Calle 10 # 4-20, Centro' }));
    });

    it('un doble toque no dispara dos altas de perfil', () => {
      const { page, clientesApi } = abrirTarjeta();
      const pendiente = new Subject<{ id: string; token: string }>();
      clientesApi.crearMiPerfil.mockReturnValue(pendiente.asObservable());

      page.crearPerfilYEnviar();
      page.crearPerfilYEnviar();

      expect(clientesApi.crearMiPerfil).toHaveBeenCalledTimes(1);
      pendiente.complete();
    });

    it('si falla el alta muestra un error honesto, conserva el borrador y no crea la OT', () => {
      const { fixture, page, clientesApi } = abrirTarjeta();
      clientesApi.crearMiPerfil.mockReturnValue(throwError(() => new ApiHttpError('boom', 500)));

      (
        fixture.nativeElement.querySelector('[data-testid="crear-perfil-y-enviar"]') as HTMLElement
      ).click();
      fixture.detectChanges();

      expect(page.errorCrearPerfil()).toContain('Tus datos siguen acá');
      expect(fixture.nativeElement.querySelector('[data-testid="error-crear-perfil"]')).not.toBeNull();
      expect(clientesApi.crearOt).toHaveBeenCalledTimes(1);
      expect(TestBed.inject(SolicitudDraftService).leer()).not.toBeNull();
    });

    it('un 409 del alta avisa que el perfil ya existe, ofrece login y conserva el borrador', () => {
      const { fixture, page, clientesApi, auth, navigate } = abrirTarjeta();
      clientesApi.crearMiPerfil.mockReturnValue(
        throwError(() => new ApiHttpError('El usuario ya tiene un perfil de cliente: 3', 409)),
      );

      (
        fixture.nativeElement.querySelector('[data-testid="crear-perfil-y-enviar"]') as HTMLElement
      ).click();
      fixture.detectChanges();

      expect(page.errorCrearPerfil()).toBe(MENSAJE_PERFIL_CLIENTE_YA_EXISTE);
      expect(page.perfilYaExistia()).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
      // El alta no se reintenta con una sesión revocada.
      expect(
        fixture.nativeElement.querySelector('[data-testid="crear-perfil-y-enviar"]'),
      ).toBeNull();
      const login = fixture.nativeElement.querySelector(
        '[data-testid="perfil-iniciar-sesion"]',
      ) as HTMLElement;
      expect(login).not.toBeNull();
      login.click();
      expect(auth.logout).toHaveBeenCalled();
      expect(TestBed.inject(SolicitudDraftService).leer()).not.toBeNull();
    });

    it('sin token de reemplazo no reintenta la OT y pide renovar la sesión', () => {
      const { fixture, page, clientesApi, auth } = abrirTarjeta();
      clientesApi.crearMiPerfil.mockReturnValue(of({ id: 'cl-new' }));

      (
        fixture.nativeElement.querySelector('[data-testid="crear-perfil-y-enviar"]') as HTMLElement
      ).click();
      fixture.detectChanges();

      expect(auth.adoptarToken).not.toHaveBeenCalled();
      expect(page.errorCrearPerfil()).toContain('la sesión necesita renovarse');
      expect(clientesApi.crearOt).toHaveBeenCalledTimes(1);
    });
  });

  it('el CTA del paso 3 vive en el footer fijo y se anuncia como acción primaria', () => {
    const { fixture, page } = setup();
    prepararSolicitud(page);
    page.avanzar();
    page.avanzar();
    fixture.detectChanges();

    expect(page.paso()).toBe(3);
    const footer = fixture.nativeElement.querySelector('ion-footer.cd-footer');
    expect(footer).not.toBeNull();
    const enviar = footer.querySelector('[data-testid="enviar"]') as HTMLElement;
    expect(enviar).not.toBeNull();
    expect(enviar.textContent).toContain('Solicitar técnico');
    expect(enviar.getAttribute('aria-busy')).toBe('false');
  });

  it('no ofrece dictado por voz', () => {
    const { fixture, page } = setup();
    prepararSolicitud(page);
    page.avanzar();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="dictar-falla"]')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Dictar por voz');
  });

  describe('flujo en tres pasos', () => {
    it('no avanza del paso 1 sin dirección válida y punto fijado', () => {
      const { fixture, page } = setup();

      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(1);

      // Dirección sin geocodificar: sigue faltando el punto.
      page.solicitudForm.controls['direccion'].setValue('Calle 15 # 3E-28');
      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(1);

      page.geocodificar();
      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(2);
    });

    it('pide la falla antes de pasar a la revisión', () => {
      const { fixture, page } = setup();
      prepararSolicitud(page);
      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(2);

      page.solicitudForm.controls['descripcionFalla'].setValue('');
      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(2);

      page.solicitudForm.controls['descripcionFalla'].setValue(
        'La heladera hace un ruido fuerte y no enfría desde ayer.',
      );
      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(3);
    });

    it('atrás retrocede un paso y en el primero sale de la solicitud', () => {
      const { fixture, page, navigate } = setup();
      prepararSolicitud(page);
      page.avanzar();
      page.avanzar();
      fixture.detectChanges();
      expect(page.paso()).toBe(3);

      page.atras();
      expect(page.paso()).toBe(2);
      page.atras();
      expect(page.paso()).toBe(1);

      page.atras();
      expect(navigate).toHaveBeenCalledWith('/cliente/panel');
    });

    it('el resumen del paso 3 muestra especialidad, falla y ubicación completas', () => {
      const { fixture, page } = setup();
      prepararSolicitud(page);
      page.setCategoria('REFRIGERACION');
      page.avanzar();
      page.avanzar();
      fixture.detectChanges();

      const texto = (testid: string) =>
        fixture.nativeElement.querySelector(`[data-testid="${testid}"]`)?.textContent ?? '';

      expect(texto('resumen-especialidad')).toContain('Refrigeración');
      expect(texto('resumen-especialidad')).toContain('Neveras y congeladores');
      expect(texto('resumen-descripcion')).toContain('El aire mini-split no enfría');
      expect(texto('resumen-direccion')).toContain('Calle 15 # 3E-28');
      expect(fixture.nativeElement.querySelector('[data-testid="resumen-solicitud"]')).not.toBeNull();
    });

    it('el CTA del footer cambia de etiqueta según el paso', () => {
      const { fixture, page } = setup();
      prepararSolicitud(page);
      fixture.detectChanges();

      const cta = () =>
        fixture.nativeElement.querySelector('[data-testid="continuar-paso"]')?.textContent ?? '';

      expect(cta()).toContain('Continuar');
      page.avanzar();
      fixture.detectChanges();
      expect(cta()).toContain('Continuar a revisión');
      expect(fixture.nativeElement.querySelector('[data-testid="enviar"]')).toBeNull();
    });
  });
});

describe('SolicitarServicioPage · la dirección no se encuentra', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('lo explica junto al campo, propone la otra vía y se retira al fijar el punto', () => {
    const { fixture, page } = setup({ geocodificar: throwError(() => new ApiHttpError('boom', 404)) });
    const error = () => (fixture.nativeElement as HTMLElement).querySelector('[data-testid="error-ubicacion"]');
    page.solicitudForm.setValue({ descripcionFalla: 'No enfría nada.', direccion: 'Calle inexistente 99' });

    page.geocodificar();
    fixture.detectChanges();
    expect(error()?.textContent).toContain('No pudimos ubicar esa dirección. Revísala o toca «Usar mi ubicación».');

    page.usarMiUbicacion();
    fixture.detectChanges();
    expect(error()).toBeNull();
  });
});

describe('solicitar: punto en el mapa', () => {
  beforeEach(() => {
    TestBed.resetTestingModule();
    window.sessionStorage.clear();
  });

  const nodo = (f: ComponentFixture<SolicitarServicioPage>, id: string) =>
    f.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

  it('sin punto no hay mapa; al ubicar la dirección aparece para ajustarlo', () => {
    const { fixture, page } = setup();
    expect(nodo(fixture, 'mapa-pin')).toBeNull();

    page.solicitudForm.controls['direccion'].setValue('Calle 15 Caobos');
    page.geocodificar();
    fixture.detectChanges();

    expect(nodo(fixture, 'mapa-pin')).not.toBeNull();
  });

  it('mover el pin cambia el punto que se envía', () => {
    const { fixture, page } = setup();
    page.solicitudForm.controls['direccion'].setValue('Calle 15 Caobos');
    page.geocodificar();
    fixture.detectChanges();

    const pin = fixture.debugElement.query(By.directive(MapaPinComponent))
      .componentInstance as MapaPinComponent;
    pin.puntoMovido.emit({ latitud: 7.9001, longitud: -72.5002 });

    expect(page.coordenadas()).toEqual({ latitud: 7.9001, longitud: -72.5002 });
  });

  it('los botones de ubicación no son pequeños (objetivo táctil de 44 px)', () => {
    const { fixture } = setup();

    expect(nodo(fixture, 'usar-ubicacion')?.getAttribute('size')).toBeNull();
    expect(nodo(fixture, 'geocodificar')?.getAttribute('size')).toBeNull();
  });
});
