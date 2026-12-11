import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EMPTY, of, Subject, throwError } from 'rxjs';
import { ConsignacionesAdminPage } from './consignaciones-admin-page';
import { LiquidacionApi } from '../../core/service/liquidacion-api';
import { TecnicosApi } from '../../core/service/tecnicos-api';
import { ESPERA_RECARGA_ADMIN_MS } from '../../core/service/admin-actividad-refresco';
import { AdminActividad, SseService } from '../../core/service/sse.service';
import { ToastService } from '../../core/alertas/toast.service';
import { ApiHttpError } from '../../core/interceptos/error.interceptor';
import { LiquidacionResponse, TecnicoResponse } from '../../core/models/common.models';

interface CanalAdmin {
  abrirAdminStream: ReturnType<typeof vi.fn>;
}

function actividad(tipo: AdminActividad['tipo']): AdminActividad {
  return { tipo, id: 'x-1', ocurridaEn: '2026-10-30T10:00:00Z' };
}

/** Canal admin falso: permite empujar actividad sin abrir un EventSource. */
function canalAdmin() {
  const eventos = new Subject<AdminActividad>();
  return { eventos, sse: { abrirAdminStream: vi.fn(() => eventos.asObservable()) } };
}

function liquidacion(overrides: Partial<LiquidacionResponse>): LiquidacionResponse {
  return {
    id: 'L1',
    otId: 'OT-1',
    otCodigo: 'OT-2026-0004',
    tecnicoId: 'TEC-1',
    tecnicoNombre: 'Juan',
    montoServicio: 100000,
    comision: 15000,
    estado: 'EN_VERIFICACION',
    medioPago: 'EFECTIVO',
    ...overrides,
  };
}

function setup(
  getTodasLiquidaciones?: ReturnType<typeof vi.fn>,
  tecnicosSinRed = false,
  sse?: CanalAdmin,
) {
  const liquidacionApi = {
    getTodasLiquidaciones: getTodasLiquidaciones ?? vi.fn(() =>
      of([
        liquidacion({ id: 'L1', estado: 'EN_VERIFICACION' }),
        liquidacion({ id: 'L2', estado: 'APROBADA', comision: 5000 }),
      ]),
    ),
    getArchivoComprobante: vi.fn(() => of({ url: 'https://bucket.test/c.jpg?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' })),
    aprobarLiquidacion: vi.fn(() => of(undefined)),
    rechazarLiquidacion: vi.fn(() => of(undefined)),
    revocarLiquidacion: vi.fn(() => of(undefined)),
  };
  const tecnicosApi = {
    getTecnicos: vi.fn(() =>
      tecnicosSinRed
        ? throwError(() => new Error('sin red'))
        : of<TecnicoResponse[]>([
            { id: 'TEC-1', nombre: 'Juan', correo: 'j@x.co', estadoOperativo: 'BLOQUEADO_POR_LIQUIDACION' },
            { id: 'TEC-2', nombre: 'Ana', correo: 'a@x.co', estadoOperativo: 'DISPONIBLE' },
          ]),
    ),
  };
  const toast = { success: vi.fn(), warning: vi.fn(), error: vi.fn() };
  TestBed.configureTestingModule({
    imports: [ConsignacionesAdminPage],
    providers: [
      provideRouter([]),
      { provide: LiquidacionApi, useValue: liquidacionApi },
      { provide: TecnicosApi, useValue: tecnicosApi },
      { provide: ToastService, useValue: toast },
      // Sin canal explícito, el stream se completa vacío: la degradación real.
      { provide: SseService, useValue: sse ?? { abrirAdminStream: () => EMPTY } },
    ],
  });
  const fixture = TestBed.createComponent(ConsignacionesAdminPage);
  fixture.detectChanges();
  return { fixture, liquidacionApi, tecnicosApi, toast };
}

describe('ConsignacionesAdminPage', () => {
  it('calcula los resúmenes de conciliación', () => {
    const { fixture } = setup();
    expect(fixture.componentInstance.enVerificacion().length).toBe(1);
    expect(fixture.componentInstance.tecnicosBloqueados().length).toBe(1);
    expect(fixture.componentInstance.totalComisionesAprobadas()).toBe(5000);
  });

  it('identifica cada consignación por el código de la OT, no por ids internos', () => {
    const { fixture } = setup();
    const texto = fixture.nativeElement.textContent as string;
    expect(texto).toContain('OT-2026-0004');
    expect(texto).not.toContain('L1');
    expect(texto).not.toContain('OT-1');
  });

  describe('acciones según el estado', () => {
    const textos = (estado: LiquidacionResponse['estado']) => {
      const { fixture } = setup(vi.fn(() => of([liquidacion({ estado })])));
      const botones: NodeListOf<HTMLButtonElement> = fixture.nativeElement.querySelectorAll('tbody button');
      return {
        botones: Array.from(botones).map((b) => b.textContent?.trim()),
        fila: (fixture.nativeElement.querySelector('tbody tr') as HTMLElement).textContent ?? '',
      };
    };

    it('en verificación ofrece aprobar y rechazar', () => {
      expect(textos('EN_VERIFICACION').botones).toEqual(['Aprobar & Desbloquear', 'Rechazar']);
    });

    it('pendiente de consignación no ofrece acciones: el backend respondería 409', () => {
      const { botones, fila } = textos('PENDIENTE_CONSIGNACION');

      expect(botones).toEqual([]);
      expect(fila).toContain('Esperando comprobante del técnico');
      expect(fila).not.toContain('Rechazado');
    });
  });

  describe('comprobante de la consignación', () => {
    const una = (overrides: Partial<LiquidacionResponse>) => vi.fn(() => of([liquidacion(overrides)]));
    const botones = (fixture: { nativeElement: HTMLElement }) =>
      Array.from(fixture.nativeElement.querySelectorAll<HTMLButtonElement>('button[data-ver-comprobante]'));

    it('ofrece «Ver comprobante» junto a la referencia cuando hay archivo', () => {
      const { fixture } = setup(una({ tieneArchivo: true, comprobanteUrl: 'REF-123' }));

      expect(botones(fixture).map((b) => b.textContent?.trim())).toEqual(['Ver comprobante']);
      expect(botones(fixture)[0].getAttribute('aria-label')).toBe('Ver comprobante de OT-2026-0004');
      expect(fixture.nativeElement.textContent).toContain('Referencia: REF-123');
    });

    it('ofrece «Ver comprobante» aunque aún no haya referencia', () => {
      const { fixture } = setup(una({ tieneArchivo: true, comprobanteUrl: undefined }));

      expect(botones(fixture).length).toBe(1);
      expect(fixture.nativeElement.textContent).not.toContain('Sin comprobante subido');
    });

    it('sin archivo solo muestra la referencia y no ofrece el botón', () => {
      const { fixture } = setup(una({ tieneArchivo: false, comprobanteUrl: 'REF-123' }));

      expect(botones(fixture).length).toBe(0);
      expect(fixture.nativeElement.textContent).toContain('Referencia: REF-123');
    });

    it('sin archivo ni referencia dice «Sin comprobante subido» (también con respuesta antigua)', () => {
      const { fixture } = setup(una({ comprobanteUrl: undefined }));

      expect(botones(fixture).length).toBe(0);
      expect(fixture.nativeElement.textContent).toContain('Sin comprobante subido');
    });

    it('un recibo heredado que es una URL sigue abriéndose como enlace', () => {
      const { fixture } = setup(una({ comprobanteUrl: 'https://recibos.test/r1.pdf' }));

      expect(fixture.nativeElement.textContent).toContain('Ver Recibo Bancario');
    });

    it('«Ver comprobante» pide el enlace de esa liquidación y lo abre en otra pestaña', () => {
      const ventana = { location: { href: 'about:blank' }, opener: {} as unknown, close: vi.fn() };
      const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
      const { fixture, liquidacionApi } = setup(una({ tieneArchivo: true, comprobanteUrl: 'REF-123' }));

      botones(fixture)[0].click();

      expect(liquidacionApi.getArchivoComprobante).toHaveBeenCalledWith('L1');
      expect(abrir).toHaveBeenCalledTimes(1);
      expect(ventana.location.href).toBe('https://bucket.test/c.jpg?X-Amz-Expires=300');
      abrir.mockRestore();
    });

    it('si el enlace no llega, cierra la pestaña en blanco y avisa', () => {
      const ventana = { location: { href: 'about:blank' }, opener: {} as unknown, close: vi.fn() };
      const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
      const { fixture, liquidacionApi, toast } = setup(una({ tieneArchivo: true, comprobanteUrl: 'REF-123' }));
      liquidacionApi.getArchivoComprobante.mockReturnValue(throwError(() => new Error('502')));

      botones(fixture)[0].click();

      expect(ventana.close).toHaveBeenCalled();
      expect(toast.error).toHaveBeenCalledWith('No se pudo abrir el archivo', 'No pudimos abrir el archivo. Inténtalo de nuevo.');
      abrir.mockRestore();
    });
  });

  it('no reporta 0 técnicos bloqueados cuando el listado de técnicos no carga', () => {
    const { fixture } = setup(undefined, true);
    const texto = fixture.nativeElement.textContent as string;

    expect(fixture.componentInstance.tecnicosDesconocidos()).toBe(true);
    expect(texto).toContain('No disponible: no pudimos cargar los técnicos');
    expect(texto).not.toContain('Con servicios en mora');
    // La cola de liquidaciones cargó bien: el fallo de técnicos no la tumba.
    expect(fixture.componentInstance.errorCarga()).toBe(false);
    // Y su única fila mockeada sigue renderizada, con los totales del resumen.
    const filas = fixture.nativeElement.querySelectorAll('tbody tr');
    expect(filas.length).toBe(2);
    expect(filas[0].textContent).toContain('OT-2026-0004');
    expect(texto).not.toContain('Sin datos');
  });

  it('avisa si las liquidaciones no cargan y reintenta', () => {
    const getTodasLiquidaciones = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new Error('sin red')))
      .mockReturnValueOnce(of([liquidacion({ id: 'L1' })]));
    const { fixture } = setup(getTodasLiquidaciones);

    expect(fixture.componentInstance.errorCarga()).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('No pudimos cargar las liquidaciones.');

    // Un fallo no autoriza a publicar ceros: el resumen se declara desconocido.
    const textoConError = fixture.nativeElement.textContent as string;
    expect(textoConError).toContain('No disponible: sin datos de liquidaciones');
    expect(textoConError).toContain('Sin datos');
    expect(textoConError).not.toContain('registros totales');
    expect(textoConError).not.toContain('Comisiones ingresadas en firme');
    expect(textoConError).not.toContain('Pendientes por conciliar extracto');
    expect(textoConError).not.toContain('$ 0 COP');

    (fixture.nativeElement.querySelector('[role="alert"] button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(getTodasLiquidaciones).toHaveBeenCalledTimes(2);
    expect(fixture.componentInstance.errorCarga()).toBe(false);
    expect(fixture.componentInstance.liquidaciones().length).toBe(1);
    // Con datos reales, el resumen vuelve a mostrar hechos.
    expect(fixture.nativeElement.textContent).toContain('1 registros totales');
    expect(fixture.nativeElement.textContent).toContain('Comisiones ingresadas en firme');
  });

  it('aprueba una liquidación y avisa', () => {
    const { fixture, liquidacionApi, toast } = setup();
    fixture.componentInstance.aprobar(liquidacion({ id: 'L1' }));
    expect(liquidacionApi.aprobarLiquidacion).toHaveBeenCalledWith('L1');
    expect(toast.success).toHaveBeenCalled();
  });

  it('rechaza con motivo válido', () => {
    const { fixture, liquidacionApi, toast } = setup();
    fixture.componentInstance.abrirRechazo(liquidacion({ id: 'L1' }));
    fixture.componentInstance.motivoCtrl.setValue('valor no coincide');

    fixture.componentInstance.confirmarRechazo();

    expect(liquidacionApi.rechazarLiquidacion).toHaveBeenCalledWith('L1', 'valor no coincide');
    expect(toast.warning).toHaveBeenCalled();
    expect(fixture.componentInstance.liqARechazar()).toBeNull();
  });

  it('no rechaza sin motivo válido', () => {
    const { fixture, liquidacionApi } = setup();
    fixture.componentInstance.abrirRechazo(liquidacion({ id: 'L1' }));
    fixture.componentInstance.motivoCtrl.setValue('x');

    fixture.componentInstance.confirmarRechazo();

    expect(liquidacionApi.rechazarLiquidacion).not.toHaveBeenCalled();
  });

  it('avisa si falla la aprobación de la conciliación y no recarga', () => {
    const { fixture, liquidacionApi, toast } = setup();
    liquidacionApi.aprobarLiquidacion.mockReturnValue(
      throwError(() => new ApiHttpError('La liquidación no está en verificación', 409)),
    );

    fixture.componentInstance.aprobar(liquidacion({ id: 'L1' }));

    expect(toast.success).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('No se pudo aprobar la conciliación', expect.any(String));
    // Solo la carga inicial: el fallo no dispara refetch.
    expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(1);
  });

  it('avisa si falla el rechazo y mantiene el modal con el motivo', () => {
    const { fixture, liquidacionApi, toast } = setup();
    liquidacionApi.rechazarLiquidacion.mockReturnValue(
      throwError(() => new ApiHttpError('La liquidación ya no está pendiente', 409)),
    );
    fixture.componentInstance.abrirRechazo(liquidacion({ id: 'L1' }));
    fixture.componentInstance.motivoCtrl.setValue('valor no coincide');

    fixture.componentInstance.confirmarRechazo();

    expect(toast.warning).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('No se pudo rechazar la liquidación', expect.any(String));
    expect(fixture.componentInstance.liqARechazar()).not.toBeNull();
    expect(fixture.componentInstance.motivoCtrl.value).toBe('valor no coincide');
    expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(1);
  });

  describe('actividad administrativa en tiempo real', () => {
    afterEach(() => vi.useRealTimers());

    it('recarga con un comprobante cargado, después de la ventana de calma', () => {
      const { eventos, sse } = canalAdmin();
      const { liquidacionApi, tecnicosApi } = setup(undefined, false, sse);
      vi.useFakeTimers();

      eventos.next(actividad('COMPROBANTE_CARGADO'));
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(2);
      expect(tecnicosApi.getTecnicos).toHaveBeenCalledTimes(2);
    });

    it('recarga con cualquier cambio de liquidación', () => {
      const { eventos, sse } = canalAdmin();
      const { liquidacionApi } = setup(undefined, false, sse);
      vi.useFakeTimers();

      eventos.next(actividad('LIQUIDACION_REGISTRADA'));
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(2);

      eventos.next(actividad('LIQUIDACION_APROBADA'));
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(3);

      eventos.next(actividad('LIQUIDACION_RECHAZADA'));
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(4);
    });

    it('ignora actividad que no es de consignaciones', () => {
      const { eventos, sse } = canalAdmin();
      const { liquidacionApi } = setup(undefined, false, sse);
      vi.useFakeTimers();

      eventos.next(actividad('DISPUTA_ABIERTA'));
      eventos.next(actividad('TECNICO_VALIDACION_RECHAZADA'));
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);

      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(1);
    });

    it('una ráfaga de eventos produce UNA sola recarga', () => {
      const { eventos, sse } = canalAdmin();
      const { liquidacionApi } = setup(undefined, false, sse);
      vi.useFakeTimers();

      eventos.next(actividad('COMPROBANTE_CARGADO'));
      eventos.next(actividad('LIQUIDACION_APROBADA'));
      eventos.next(actividad('COMPROBANTE_CARGADO'));

      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(2);
    });

    it('no solapa recargas: con una en vuelo deja UNA pendiente', () => {
      const enVuelo = new Subject<LiquidacionResponse[]>();
      const getTodasLiquidaciones = vi
        .fn()
        .mockReturnValueOnce(of([liquidacion({ id: 'L1' })]))
        .mockReturnValueOnce(enVuelo.asObservable())
        .mockReturnValue(of([liquidacion({ id: 'L1' })]));
      const { eventos, sse } = canalAdmin();
      const { liquidacionApi } = setup(getTodasLiquidaciones, false, sse);
      vi.useFakeTimers();

      eventos.next(actividad('COMPROBANTE_CARGADO'));
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(2);

      // Llega más actividad mientras la recarga sigue en vuelo.
      eventos.next(actividad('LIQUIDACION_APROBADA'));
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);
      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(2);

      // Al terminar, recién ahí corre la pendiente (una sola).
      enVuelo.next([liquidacion({ id: 'L1' })]);
      enVuelo.complete();
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);

      expect(liquidacionApi.getTodasLiquidaciones).toHaveBeenCalledTimes(3);
    });

    it('al destruir la pantalla no queda un refresco pendiente', () => {
      const getTodasLiquidaciones = vi.fn(() => of([liquidacion({ id: 'L1' })]));
      const { eventos, sse } = canalAdmin();
      const { fixture } = setup(getTodasLiquidaciones, false, sse);
      vi.useFakeTimers();

      eventos.next(actividad('COMPROBANTE_CARGADO'));
      fixture.destroy();
      vi.advanceTimersByTime(ESPERA_RECARGA_ADMIN_MS);

      expect(getTodasLiquidaciones).toHaveBeenCalledTimes(1);
    });
  });
});

describe('referencia de la consignación', () => {
  afterEach(() => TestBed.resetTestingModule());

  const pintar = (comprobanteUrl: string) => {
    const { fixture } = setup(
      vi.fn(() => of([liquidacion({ comprobanteUrl, referenciaPago: undefined })])),
    );
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('un número se muestra como texto, no como enlace roto', () => {
    const html = pintar('TRX-12345');

    expect(html.textContent).toContain('Referencia: TRX-12345');
    expect(html.querySelector('a[href="TRX-12345"]')).toBeNull();
    expect(html.textContent).not.toContain('Sin comprobante subido');
  });

  it('un enlace sigue abriéndose como recibo', () => {
    const html = pintar('https://recibos.example/1.jpg');

    expect(html.querySelector('a[href="https://recibos.example/1.jpg"]')).not.toBeNull();
  });
});

describe('revocar una aprobación', () => {
  afterEach(() => TestBed.resetTestingModule());

  const pintar = (cambios: Partial<LiquidacionResponse>) =>
    setup(vi.fn(() => of([liquidacion(cambios)])));
  const botonRevocar = (raiz: HTMLElement) => raiz.querySelector<HTMLButtonElement>('[data-revocar]');

  it('una aprobada por el sistema lo dice y ofrece revocar', () => {
    const { fixture } = pintar({ estado: 'APROBADA', aprobadaPor: 'SISTEMA' });
    const html = fixture.nativeElement as HTMLElement;

    expect(html.textContent).toContain('Aprobada automáticamente');
    expect(botonRevocar(html)).not.toBeNull();
  });

  it('lo que no está aprobado no se puede revocar', () => {
    const { fixture } = pintar({ estado: 'EN_VERIFICACION' });

    expect(botonRevocar(fixture.nativeElement)).toBeNull();
  });

  it('pide el motivo y revoca, sin pasar por el rechazo', () => {
    const { fixture, liquidacionApi } = pintar({ estado: 'APROBADA', aprobadaPor: 'PERSONA' });

    botonRevocar(fixture.nativeElement)!.click();
    fixture.detectChanges();
    fixture.componentInstance.motivoCtrl.setValue('El pago no llegó');
    fixture.componentInstance.confirmarRechazo();

    expect(liquidacionApi.revocarLiquidacion).toHaveBeenCalledWith('L1', 'El pago no llegó');
    expect(liquidacionApi.rechazarLiquidacion).not.toHaveBeenCalled();
  });
});

describe('modal accesible', () => {
  it('es un diálogo con título y se cierra con Escape', () => {
    TestBed.resetTestingModule();
    const { fixture } = setup();
    const pagina = fixture.componentInstance;
    pagina.liqARechazar.set({ id: 'L1', estado: 'EN_VERIFICACION', tecnicoNombre: 'Juan' } as never);
    fixture.detectChanges();

    const panel = (fixture.nativeElement as HTMLElement).querySelector('[aria-modal="true"]');
    expect(panel?.getAttribute('role')).toMatch(/^(alert)?dialog$/);
    expect(panel?.getAttribute('aria-labelledby')).toBe('titulo-rechazo-consignacion');
    expect(panel?.querySelector('#titulo-rechazo-consignacion')).not.toBeNull();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();

    expect(pagina.liqARechazar()).toBeNull();
  });
});
