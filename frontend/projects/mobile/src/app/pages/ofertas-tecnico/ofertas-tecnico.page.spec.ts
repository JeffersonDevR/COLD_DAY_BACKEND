import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter, Router } from '@angular/router';
import { provideIonicAngular } from '@ionic/angular';
import { signal } from '@angular/core';
import { Observable, of, Subject, throwError } from 'rxjs';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { OfertaTecnicoResponse, OtResponse, TecnicoResponse } from '@core/models/common.models';
import { SseService, OfertaCreada } from '@core/service/sse.service';
import { TecnicosApi } from '@core/service/tecnicos-api';
import { OtApi } from '@core/service/ot-api';
import { TecnicoPresenciaService } from '@core/service/tecnico-presencia.service';
import { MobileGeolocationService } from '../../core/geolocation-native';
import { MobileToastService } from '../../core/toast.service';
import { OfertasTecnicoPage } from './ofertas-tecnico.page';

type Stub = ReturnType<typeof vi.fn>;

function tecnico(overrides: Partial<TecnicoResponse> = {}): TecnicoResponse {
  return {
    id: 'tec-1',
    nombre: 'Lucas Vega',
    correo: 'lucas@coldday.com',
    estadoValidacion: 'APROBADO',
    estadoOperativo: 'DISPONIBLE',
    ...overrides,
  };
}

function ot(overrides: Partial<OtResponse> = {}): OtResponse {
  return {
    id: 'ot1',
    codigo: 'OT-2026-0011',
    categoriaServicio: 'AIRE_ACONDICIONADO',
    descripcionFalla: 'No enfría.',
    direccion: 'Calle 15 # 3E-28',
    estado: 'BUSCANDO_TECNICO',
    auxiliaresRequeridos: 0,
    ...overrides,
  };
}

function oferta(overrides: Partial<OfertaTecnicoResponse> = {}): OfertaTecnicoResponse {
  return {
    id: 'of1',
    otId: 'ot1',
    ot: ot(),
    tecnicoId: 'tec-1',
    distanciaKm: 3.2,
    radioVigenteKm: 5,
    segundosRestantes: 42,
    estado: 'PENDIENTE',
    fechaCreacion: '2026-11-04T10:00:00Z',
    ...overrides,
  };
}

function setup({
  tecnicoApi,
  ofertasApi,
  estimarTarifa = vi.fn(() => of({ tarifa: 30000, fueraDeRango: false })),
  ubicacionApagada = false,
  posicion = of({ latitud: 7.89, longitud: -72.5 }),
}: {
  ubicacionApagada?: boolean;
  estimarTarifa?: Stub;
  posicion?: Observable<{ latitud: number; longitud: number }>;
  tecnicoApi?: { getMiPerfil?: Stub };
  ofertasApi?: { getOfertasParaTecnico?: Stub; aceptarOferta?: Stub };
} = {}) {
  const api = {
    getMiPerfil: tecnicoApi?.getMiPerfil ?? vi.fn(() => of(tecnico())),
    getOfertasParaTecnico: ofertasApi?.getOfertasParaTecnico ?? vi.fn(() => of([oferta()])),
    aceptarOferta: ofertasApi?.aceptarOferta ?? vi.fn(() => of(true)),
  };
  const toast = { success: vi.fn(), info: vi.fn(), warning: vi.fn(), error: vi.fn() };
  const presencia = {
    modo: signal(ubicacionApagada ? 'apagada' : 'compartiendo'),
    motivo: signal<string | null>(null),
    activar: vi.fn(),
    reintentar: vi.fn(),
  };
  const geolocation = { obtenerPosicion: vi.fn(() => posicion) };
  const sse = { abrirOfertasTecnico: vi.fn(() => new Subject<OfertaCreada>()) };

  TestBed.configureTestingModule({
    imports: [OfertasTecnicoPage],
    providers: [
      provideIonicAngular(),
      provideHttpClient(),
      provideRouter([]),
      { provide: TecnicosApi, useValue: api },
      { provide: OtApi, useValue: { estimarTarifa } },
      { provide: SseService, useValue: sse },
      { provide: TecnicoPresenciaService, useValue: presencia },
      { provide: MobileGeolocationService, useValue: geolocation },
      { provide: MobileToastService, useValue: toast },
    ],
  });

  const router = TestBed.inject(Router);
  const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

  const fixture: ComponentFixture<OfertasTecnicoPage> =
    TestBed.createComponent(OfertasTecnicoPage);
  fixture.detectChanges();

  return { fixture, api, toast, navigate, presencia, geolocation, estimarTarifa };
}

function texto(fixture: ComponentFixture<OfertasTecnicoPage>): string {
  return (fixture.nativeElement.textContent as string) ?? '';
}

describe('OfertasTecnicoPage (B1)', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('avisa que sin ubicación no hay ofertas cercanas y la activa tras pedir el permiso', () => {
    const { fixture, presencia, geolocation } = setup({ ubicacionApagada: true });
    const boton = fixture.nativeElement.querySelector(
      '[data-testid="radar-activar-ubicacion"]',
    ) as HTMLElement;
    expect(boton).toBeTruthy();

    fixture.componentInstance.activarUbicacion();

    expect(geolocation.obtenerPosicion).toHaveBeenCalled();
    expect(presencia.activar).toHaveBeenCalled();
  });

  it('no activa el reporte si el permiso de ubicación se niega', () => {
    const { fixture, presencia, toast } = setup({
      ubicacionApagada: true,
      posicion: throwError(() => new Error('Permiso de ubicación denegado.')),
    });

    fixture.componentInstance.activarUbicacion();

    expect(presencia.activar).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalled();
  });

  it('no muestra el aviso de ubicación cuando ya se está compartiendo', () => {
    const { fixture } = setup();
    expect(
      fixture.nativeElement.querySelector('[data-testid="radar-ubicacion-apagada"]'),
    ).toBeNull();
  });

  it('muestra la oferta con distancia y vencimiento', () => {
    const { fixture } = setup();
    expect(texto(fixture)).toContain('OT-2026-0011');
    expect(texto(fixture)).toContain('3,2 km');
    expect(texto(fixture)).toContain('Expira en 42s');
    expect(texto(fixture)).toContain('Aceptar servicio');
  });

  it('no inventa distancia cuando el backend todavía no la expone', () => {
    const { fixture } = setup({
      ofertasApi: {
        getOfertasParaTecnico: vi.fn(() => of([oferta({ distanciaKm: 0 })])),
      },
    });
    expect(texto(fixture)).toContain('Dentro de tu radio');
    expect(texto(fixture)).not.toContain('A 0 km');
  });

  it('acepta con 0 auxiliares por defecto y navega al panel', () => {
    const { fixture, api, navigate } = setup();
    fixture.componentInstance.aceptar(oferta());
    expect(api.aceptarOferta).toHaveBeenCalledWith('of1', 'tec-1', 0);
    expect(navigate).toHaveBeenCalledWith(['/tecnico/ejecucion', 'ot1']);
  });

  it('envía los auxiliares declarados', () => {
    const { fixture, api } = setup();
    fixture.componentInstance.setAuxiliares('ot1', 2);
    fixture.componentInstance.aceptar(oferta());
    expect(api.aceptarOferta).toHaveBeenCalledWith('of1', 'tec-1', 2);
  });

  it('un 409 explica la concurrencia sin inventar otras causas', () => {
    const { fixture, toast } = setup({
      ofertasApi: { aceptarOferta: vi.fn(() => throwError(() => new ApiHttpError('tomada', 409))) },
    });
    fixture.componentInstance.aceptar(oferta());
    expect(toast.error).toHaveBeenCalled();
    expect(toast.error.mock.calls[0]?.[1]).toContain('otro técnico');
  });

  it('bloquea aceptar cuando la validación no está aprobada', () => {
    const { fixture, api } = setup({
      tecnicoApi: { getMiPerfil: vi.fn(() => of(tecnico({ estadoValidacion: 'PENDIENTE' }))) },
    });

    expect(fixture.nativeElement.querySelector('[data-testid="radar-no-habilitado"]')).toBeTruthy();
    const boton = fixture.nativeElement.querySelector(
      '[data-testid="aceptar-ot1"]',
    ) as HTMLButtonElement | null;
    expect(boton === null || boton.disabled).toBe(true);
    expect(api.aceptarOferta).not.toHaveBeenCalled();
  });

  it('muestra el estado vacío cuando no hay ofertas', () => {
    const { fixture } = setup({ ofertasApi: { getOfertasParaTecnico: vi.fn(() => of([])) } });
    expect(fixture.nativeElement.querySelector('[data-testid="radar-vacio"]')).toBeTruthy();
  });

  it('el estado vacío ofrece volver al panel', () => {
    const { fixture, navigate } = setup({
      ofertasApi: { getOfertasParaTecnico: vi.fn(() => of([])) },
    });
    const cta = fixture.nativeElement.querySelector('[data-testid="radar-ir-panel"]') as HTMLButtonElement;
    expect(cta).toBeTruthy();
    cta.click();
    expect(navigate).toHaveBeenCalledWith(['/tecnico/ots']);
  });

  it('muestra error con reintentar', () => {
    const { fixture } = setup({
      ofertasApi: {
        getOfertasParaTecnico: vi.fn(() => throwError(() => new ApiHttpError('boom', 500))),
      },
    });
    expect(fixture.nativeElement.querySelector('[data-testid="radar-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="radar-reintentar"]')).toBeTruthy();
  });

  it('el héroe cuenta las ofertas activas en singular', () => {
    const { fixture } = setup();
    expect(
      fixture.nativeElement.querySelector('[data-testid="radar-conteo"]')?.textContent?.trim(),
    ).toContain('1 oferta cerca de ti');
  });

  it('el conteo pasa a plural con varias ofertas', () => {
    const { fixture } = setup({
      ofertasApi: {
        getOfertasParaTecnico: vi.fn(() =>
          of([oferta(), oferta({ id: 'of2', otId: 'ot2', ot: ot({ id: 'ot2' }) })]),
        ),
      },
    });
    expect(texto(fixture)).toContain('2 ofertas cerca de ti');
  });

  it('la falla encabeza la tarjeta y la categoría usa su etiqueta canónica', () => {
    const { fixture } = setup();
    const tarjeta = fixture.nativeElement.querySelector('[data-testid="oferta-ot1"]');
    expect(tarjeta?.querySelector('.cd-oferta__titulo')?.textContent).toContain('No enfría.');
    expect(tarjeta?.querySelector('.cd-oferta__icono')?.getAttribute('aria-hidden')).toBe('true');
    expect(texto(fixture)).toContain('Aire acondicionado');
  });

  it('cada categoría mapea a su icono registrado', () => {
    const { fixture } = setup();
    const page = fixture.componentInstance;
    expect(page.iconoCategoria('AIRE_ACONDICIONADO')).toBe('thermometer-outline');
    expect(page.iconoCategoria('REFRIGERACION')).toBe('snow-outline');
    expect(page.iconoCategoria('LAVADORAS')).toBe('water-outline');
    expect(page.iconoCategoria('ELECTRICIDAD')).toBe('flash-outline');
    expect(page.iconoCategoria('CAMARAS_VIGILANCIA')).toBe('videocam-outline');
  });
});

describe('Radar: deslizar para recargar', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('tiene el indicador en la pantalla', () => {
    const { fixture } = setup();
    expect(fixture.nativeElement.querySelector('ion-refresher[slot="fixed"]')).not.toBeNull();
  });

  it('trae los datos nuevos', () => {
    const contexto = setup();
    const { fixture } = contexto;
    contexto.api.getOfertasParaTecnico.mockReturnValue(of([]));
    fixture.componentInstance.recargar().subscribe();
    fixture.detectChanges();
    expect(fixture.componentInstance.ofertas()).toHaveLength(0);
  });

  it('si falla, entrega el error y conserva lo que se ve', () => {
    const contexto = setup();
    const { fixture } = contexto;
    contexto.api.getOfertasParaTecnico.mockReturnValue(throwError(() => new ApiHttpError('boom', 500)));
    const error = vi.fn();
    fixture.componentInstance.recargar().subscribe({ error });
    fixture.detectChanges();
    expect(error).toHaveBeenCalled();
    expect(fixture.componentInstance.ofertas()).toHaveLength(1);
  });
});

describe('Radar: deslizar sin perfil cargado', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('trae el perfil y de una vez las ofertas', () => {
    const getMiPerfil = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new ApiHttpError('boom', 500)))
      .mockReturnValue(of(tecnico()));
    const { fixture, api } = setup({ tecnicoApi: { getMiPerfil } });

    fixture.componentInstance.recargar().subscribe();

    expect(api.getOfertasParaTecnico).toHaveBeenCalled();
    expect(fixture.componentInstance.ofertas()).toHaveLength(1);
  });
});

describe('OfertasTecnicoPage · información antes de aceptar', () => {
  afterEach(() => TestBed.resetTestingModule());

  const conPunto = () => oferta({ ot: ot({ punto: { latitud: 7.89, longitud: -72.5 } }) });
  const montar = (estimarTarifa?: Stub) =>
    setup({
      ofertasApi: { getOfertasParaTecnico: vi.fn(() => of([conPunto()])) },
      ...(estimarTarifa ? { estimarTarifa } : {}),
    });
  const tocar = (fixture: ComponentFixture<OfertasTecnicoPage>, id: string) => {
    (fixture.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement).click();
    fixture.detectChanges();
  };

  it('explica qué son los auxiliares una sola vez, no en cada oferta', () => {
    const { fixture } = setup({
      ofertasApi: {
        getOfertasParaTecnico: vi.fn(() =>
          of([oferta(), oferta({ id: 'of2', ot: ot({ id: 'ot2' }) })]),
        ),
      },
    });

    expect((texto(fixture).match(/No se cobran/g) ?? []).length).toBe(1);
    expect(
      fixture.nativeElement.querySelector('[data-testid="oferta-ot1"]')?.textContent ?? '',
    ).not.toContain('No se cobran');
  });

  it('la distancia es un chip con icono y valor en negrita', () => {
    const { fixture } = setup();
    const chip = fixture.nativeElement.querySelector('[data-testid="oferta-distancia"]') as HTMLElement;

    expect(chip.querySelector('ion-icon')).toBeTruthy();
    expect(chip.querySelector('strong')?.textContent?.trim()).toBe('3,2 km');
  });

  it.each([
    [200, 'normal'],
    [90, 'alta'],
    [20, 'critica'],
  ])('con %i s restantes la barra marca urgencia %s y conserva el texto', (s, nivel) => {
    const { fixture } = setup({
      ofertasApi: { getOfertasParaTecnico: vi.fn(() => of([oferta({ segundosRestantes: s })])) },
    });
    const barra = fixture.nativeElement.querySelector('[data-testid="oferta-tiempo"]') as HTMLElement;

    expect(barra.getAttribute('data-urgencia')).toBe(nivel);
    expect(texto(fixture)).toContain('Expira en');
  });

  it('muestra el valor estimado de la visita y lo pide una sola vez por oferta', () => {
    const { fixture, estimarTarifa } = montar();

    expect(texto(fixture)).toContain('Visita estimada: $ 30.000 COP');
    fixture.componentInstance.reintentar();
    expect(estimarTarifa).toHaveBeenCalledTimes(1);
    expect(estimarTarifa).toHaveBeenCalledWith({ latitud: 7.89, longitud: -72.5 });
  });

  it('sin estimación no inventa el valor', () => {
    const fallo = montar(vi.fn(() => throwError(() => new ApiHttpError('boom', 500))));
    expect(texto(fallo.fixture)).not.toContain('Visita estimada');
    TestBed.resetTestingModule();

    const lejos = montar(vi.fn(() => of({ tarifa: null, fueraDeRango: true })));
    expect(texto(lejos.fixture)).not.toContain('Visita estimada');
  });

  it('un toque no acepta: primero confirma lo que vas a tomar', () => {
    const { fixture, api } = montar();
    fixture.componentInstance.setAuxiliares('ot1', 2);

    tocar(fixture, 'aceptar-ot1');

    expect(api.aceptarOferta).not.toHaveBeenCalled();
    const hoja = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement;
    expect(hoja.textContent).toContain('Calle 15 # 3E-28');
    expect(hoja.textContent).toContain('Auxiliares: 2');
    expect(hoja.textContent).toContain('Visita estimada: $ 30.000 COP');

    tocar(fixture, 'confirmar-aceptar');

    expect(api.aceptarOferta).toHaveBeenCalledWith('of1', 'tec-1', 2);
    expect(fixture.nativeElement.querySelector('[role="dialog"]')).toBeNull();
  });

  it('«Volver» no toma la orden', () => {
    const { fixture, api } = montar();

    tocar(fixture, 'aceptar-ot1');
    tocar(fixture, 'confirmar-volver');

    expect(api.aceptarOferta).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[role="dialog"]')).toBeNull();
  });
});

describe('OfertasTecnicoPage · falla el perfil', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('muestra el error con Reintentar, no «No hay ofertas», y reintentar trae el perfil', () => {
    const getMiPerfil = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new ApiHttpError('boom', 500)))
      .mockReturnValue(of(tecnico()));
    const { fixture, api } = setup({ tecnicoApi: { getMiPerfil } });
    const html = fixture.nativeElement as HTMLElement;

    expect(html.querySelector('[data-testid="radar-error"]')).not.toBeNull();
    expect(html.textContent).not.toContain('No hay ofertas activas');

    (html.querySelector('[data-testid="radar-reintentar"]') as HTMLElement).click();
    fixture.detectChanges();

    expect(getMiPerfil).toHaveBeenCalledTimes(2);
    expect(api.getOfertasParaTecnico).toHaveBeenCalledWith('tec-1');
    expect(html.querySelector('[data-testid="radar-error"]')).toBeNull();
  });
});

describe('Radar: el bloqueo por liquidación se revisa', () => {
  afterEach(() => TestBed.resetTestingModule());

  const bloqueo = (fixture: ComponentFixture<OfertasTecnicoPage>) =>
    fixture.nativeElement.querySelector('[data-testid="radar-bloqueado"]');

  it('al volver a la pestaña, si la consignación ya se aprobó, quita «Operación bloqueada»', () => {
    const getMiPerfil = vi
      .fn()
      .mockReturnValueOnce(of(tecnico({ estadoOperativo: 'BLOQUEADO_POR_LIQUIDACION' })))
      .mockReturnValue(of(tecnico({ estadoOperativo: 'FUERA_DE_SERVICIO' })));
    const { fixture } = setup({ tecnicoApi: { getMiPerfil } });
    expect(bloqueo(fixture)).not.toBeNull();

    fixture.componentInstance.ionViewWillEnter();
    fixture.detectChanges();

    expect(bloqueo(fixture)).toBeNull();
  });

  it('deslizar trae el perfil aunque ya estuviera cargado', () => {
    const getMiPerfil = vi
      .fn()
      .mockReturnValueOnce(of(tecnico({ estadoOperativo: 'BLOQUEADO_POR_LIQUIDACION' })))
      .mockReturnValue(of(tecnico({ estadoOperativo: 'FUERA_DE_SERVICIO' })));
    const { fixture } = setup({ tecnicoApi: { getMiPerfil } });

    fixture.componentInstance.recargar().subscribe();
    fixture.detectChanges();

    expect(bloqueo(fixture)).toBeNull();
  });

  it('si el perfil falla al deslizar, conserva el que había y actualiza las ofertas', () => {
    const getMiPerfil = vi
      .fn()
      .mockReturnValueOnce(of(tecnico()))
      .mockReturnValue(throwError(() => new ApiHttpError('boom', 500)));
    const { fixture, api } = setup({ tecnicoApi: { getMiPerfil } });
    const error = vi.fn();

    fixture.componentInstance.recargar().subscribe({ error });

    expect(error).not.toHaveBeenCalled();
    expect(api.getOfertasParaTecnico).toHaveBeenCalledTimes(2);
    expect(fixture.componentInstance.tecnico()?.id).toBe('tec-1');
  });
});
