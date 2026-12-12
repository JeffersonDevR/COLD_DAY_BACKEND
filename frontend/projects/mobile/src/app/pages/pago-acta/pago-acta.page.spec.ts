import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideIonicAngular } from '@ionic/angular';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { of, throwError, Subject } from 'rxjs';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { OtApi } from '@core/service/ot-api';
import { SseService, OtEstadoCambiado } from '@core/service/sse.service';
import { ActaGarantia, OtResponse, TarifaEstimadaResponse } from '@core/models/common.models';
import { POLL_INTERVAL_MS } from '@core/service/visible-tab-polling';
import { MobileToastService } from '../../core/toast.service';
import { PagoActaPage } from './pago-acta.page';

function ot(overrides: Partial<OtResponse> = {}): OtResponse {
  return {
    id: 'ot1',
    codigo: 'OT-2026-0009',
    categoriaServicio: 'AIRE_ACONDICIONADO',
    descripcionFalla: 'No enfría y gotea agua.',
    direccion: 'Calle 15 # 3E-28',
    barrio: 'Caobos',
    estado: 'FINALIZADA',
    auxiliaresRequeridos: 0,
    tecnicoId: 'tec-1',
    tecnicoNombre: 'Carlos Pérez',
    punto: { latitud: 7.89, longitud: -72.5 },
    presupuesto: { aprobado: true, total: 350000, manoObra: 200000, repuestos: 150000 },
    ...overrides,
  };
}

const ESTIMACION: TarifaEstimadaResponse = {
  distanciaKm: 12.4,
  tarifaFuente: 'ROAD',
  banda: 1,
  tarifa: 45000,
  fueraDeRango: false,
};

const FIRMA = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==';

/** Data URL the stub canvas exports; tests may blank it to force a failure. */
let dataUrlExportado = FIRMA;

/** Free-form vitest mock: the TestBed useValue does not constrain it. */
type Stub = ReturnType<typeof vi.fn>;

function setup({
  otApi,
  sse,
  orden = ot(),
}: {
  otApi?: { getOtById?: Stub; firmarActaGarantia?: Stub };
  sse?: { abrirOtStream: ReturnType<typeof vi.fn> };
  orden?: OtResponse;
} = {}) {
  const ctxStub = {
    beginPath: vi.fn(),
    moveTo: vi.fn(),
    lineTo: vi.fn(),
    stroke: vi.fn(),
    clearRect: vi.fn(),
    strokeStyle: '',
    lineWidth: 0,
    lineCap: '',
  };
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(
    ctxStub as unknown as CanvasRenderingContext2D,
  );
  const toDataURLSpy = vi
    .spyOn(HTMLCanvasElement.prototype, 'toDataURL')
    .mockImplementation(() => dataUrlExportado);

  const getOtById = otApi?.getOtById ?? vi.fn(() => of(orden));
  const firmarActaGarantia = otApi?.firmarActaGarantia ?? vi.fn(() => of(undefined));

  const api = { getOtById, firmarActaGarantia };
  const sseMock = sse ?? { abrirOtStream: vi.fn(() => new Subject<OtEstadoCambiado>()) };
  const toast = {
    success: vi.fn(),
    info: vi.fn(),
    warning: vi.fn(),
    error: vi.fn(),
  };

  TestBed.configureTestingModule({
    imports: [PagoActaPage],
    providers: [
      provideIonicAngular(),
      provideHttpClient(),
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: 'ot1' })) } },
      { provide: OtApi, useValue: api },
      { provide: SseService, useValue: sseMock },
      { provide: MobileToastService, useValue: toast },
    ],
  });

  const router = TestBed.inject(Router);
  const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

  const fixture: ComponentFixture<PagoActaPage> = TestBed.createComponent(PagoActaPage);
  fixture.detectChanges();

  return { fixture, api, sseMock, toast, navigate, ctxStub, toDataURLSpy };
}

function texto(fixture: ComponentFixture<PagoActaPage>): string {
  return fixture.nativeElement.textContent as string;
}

function click(fixture: ComponentFixture<PagoActaPage>, testid: string): void {
  const el = fixture.nativeElement.querySelector(`[data-testid="${testid}"]`) as HTMLElement | null;
  expect(el, `element ${testid} present`).not.toBeNull();
  el!.click();
  fixture.detectChanges();
}

/** Deja la página con al menos un trazo dibujado en el canvas. */
function conFirma(fixture: ComponentFixture<PagoActaPage>): PagoActaPage {
  const page = fixture.componentInstance;
  page.startDrawing({ clientX: 10, clientY: 10 } as PointerEvent);
  page.draw({ clientX: 20, clientY: 20 } as PointerEvent);
  expect(page.hasFirma()).toBe(true);
  return page;
}

function botonActa(fixture: ComponentFixture<PagoActaPage>): HTMLButtonElement {
  return fixture.nativeElement.querySelector('[data-testid="registrar-acta"]') as HTMLButtonElement;
}

function cambiarPestana(estado: 'visible' | 'hidden'): void {
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => estado });
  document.dispatchEvent(new Event('visibilitychange'));
}

describe('PagoActaPage móvil (A8)', () => {
  beforeEach(() => {
    TestBed.resetTestingModule();
    dataUrlExportado = FIRMA;
    cambiarPestana('visible');
  });

  afterEach(() => {
    delete (document as { visibilityState?: string }).visibilityState;
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('carga la OT y pinta el desglose con montos en formato es-CO', () => {
    const { fixture, api } = setup({});

    expect(api.getOtById).toHaveBeenCalledWith('ot1');
    expect(texto(fixture)).toContain('OT-2026-0009');
    expect(
      fixture.nativeElement.querySelector('[data-testid="costo-mano-obra"]')?.textContent,
    ).toContain('200.000');
    expect(
      fixture.nativeElement.querySelector('[data-testid="costo-repuestos"]')?.textContent,
    ).toContain('150.000');
    const total = fixture.nativeElement.querySelector('[data-testid="costo-total"]')?.textContent;
    expect(total).toContain('350.000');
    expect(total).toContain('COP');
    // El split de comisión es información interna: no se muestra al cliente.
    expect(fixture.nativeElement.querySelector('[data-testid="comision-plataforma"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="liquido-tecnico"]')).toBeNull();
  });

  it('la visita nunca se consulta: la fila muestra "Por confirmar"', () => {
    const { fixture } = setup({});

    expect(fixture.nativeElement.querySelector('[data-testid="costo-visita"]')?.textContent).toContain(
      'Por confirmar',
    );
  });

  it('la tarifa de visita registrada en la OT se muestra y suma al total', () => {
    const { fixture } = setup({ orden: ot({ tarifaVisita: 20000 }) });

    expect(fixture.nativeElement.querySelector('[data-testid="costo-visita"]')?.textContent).toContain(
      '20.000',
    );
    expect(fixture.nativeElement.querySelector('[data-testid="costo-total"]')?.textContent).toContain(
      '370.000',
    );
    expect(texto(fixture)).toContain('Tarifa por distancia registrada en la orden');
  });

  it('con la visita ya pagada la descuenta y muestra el saldo por pagar', () => {
    const { fixture } = setup({ orden: ot({ tarifaVisita: 20000, visitaPagada: true }) });
    const nodo = (id: string) => fixture.nativeElement.querySelector(`[data-testid="${id}"]`);

    expect(nodo('costo-total')?.textContent).toContain('370.000');
    expect(nodo('visita-abonada')?.textContent).toContain('20.000');
    expect(nodo('saldo-pendiente')?.textContent).toContain('350.000');
  });

  it('sin visita pagada no muestra abono ni saldo', () => {
    const { fixture } = setup({ orden: ot({ tarifaVisita: 20000 }) });

    expect(fixture.nativeElement.querySelector('[data-testid="saldo-pendiente"]')).toBeNull();
  });

  it('si la estimación existe, el total la incluye y no se expone el split interno', () => {
    const { fixture } = setup({});
    const page = fixture.componentInstance;

    page.estimacion.set(ESTIMACION);
    fixture.detectChanges();

    expect(page.totalMonto()).toBe(395000);
    expect(fixture.nativeElement.querySelector('[data-testid="costo-total"]')?.textContent).toContain(
      '395.000',
    );
    expect(texto(fixture)).not.toContain('Comisión');
    expect(texto(fixture)).not.toContain('líquido');
  });

  it('sin presupuesto las filas muestran "Por confirmar" y el aviso honesto', () => {
    const { fixture } = setup({ orden: ot({ presupuesto: undefined }) });

    expect(fixture.nativeElement.querySelector('[data-testid="presupuesto-pendiente"]')).not.toBeNull();
    expect(texto(fixture)).toContain('Sin presupuesto registrado');
    expect(fixture.nativeElement.querySelector('[data-testid="costo-mano-obra"]')?.textContent).toContain(
      'Por confirmar',
    );
    expect(fixture.nativeElement.querySelector('[data-testid="costo-repuestos"]')?.textContent).toContain(
      'Por confirmar',
    );
    expect(texto(fixture)).not.toContain('NaN');
  });

  it('no renderiza ningún selector de medio de pago (ningún endpoint lo recibe)', () => {
    const { fixture } = setup({});

    expect(texto(fixture)).not.toContain('Medio de Pago');
    expect(texto(fixture)).not.toContain('Transferencia');
    expect(texto(fixture)).not.toContain('Efectivo');
  });

  it('muestra la cláusula legal con técnico, categoría, dirección y barrio', () => {
    const { fixture } = setup({});

    const clausula = fixture.nativeElement.querySelector(
      '[data-testid="acta-clausula"]',
    ) as HTMLElement;
    expect(clausula.textContent).toContain('ACTA DE CONFORMIDAD Y SERVICIO:');
    expect(clausula.textContent).toContain('el técnico Carlos Pérez');
    expect(clausula.textContent).toContain('AIRE ACONDICIONADO');
    expect(clausula.textContent).toContain('Calle 15 # 3E-28');
    expect(clausula.textContent).toContain('Caobos');
    expect(clausula.textContent).toContain('90 días calendario');
    expect(clausula.textContent).toContain('COLD DAY S.A.S.');
    expect(texto(fixture)).toContain('NIT 901.849.201-4');
  });

  it('una carga fallida muestra el banner y Reintentar vuelve a pedir la OT', () => {
    const getOtById = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new ApiHttpError('boom', 500)))
      .mockReturnValue(of(ot()));
    const { fixture } = setup({ otApi: { getOtById } });

    expect(fixture.nativeElement.querySelector('[data-testid="ot-error"]')).not.toBeNull();

    click(fixture, 'ot-reintentar');

    expect(getOtById).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.querySelector('[data-testid="ot-error"]')).toBeNull();
    expect(texto(fixture)).toContain('OT-2026-0009');
  });

  it('un 403 en la carga se traduce a copy humano (nunca el string crudo)', () => {
    const { fixture } = setup({
      otApi: {
        getOtById: vi.fn(() =>
          throwError(() => new ApiHttpError('orden 9 ajena a usuario 7', 403)),
        ),
      },
    });

    expect(texto(fixture)).toContain('permisos');
    expect(texto(fixture)).not.toContain('usuario 7');
  });

  it('el CTA queda deshabilitado sin firma aunque la OT esté FINALIZADA', () => {
    const { fixture } = setup({});

    expect(botonActa(fixture).disabled).toBe(true);
    expect(fixture.nativeElement.querySelector('[data-testid="acta-no-finalizada"]')).toBeNull();
  });

  it('antes de FINALIZADA solo explica cuándo se firma: sin cláusula, lienzo ni botón', () => {
    const { fixture } = setup({ orden: ot({ estado: 'EN_REPARACION' }) });
    const html = fixture.nativeElement as HTMLElement;

    expect(html.querySelector('[data-testid="acta-no-finalizada"]')?.textContent).toContain(
      'El acta se registra al finalizar el servicio',
    );
    expect(html.querySelector('[data-testid="acta-clausula"]')).toBeNull();
    expect(html.querySelector('[data-testid="firma-canvas"]')).toBeNull();
    expect(html.querySelector('[data-testid="registrar-acta"]')).toBeNull();
  });

  it('fuera de FINALIZADA registrarActa no llama al endpoint ni con firma', () => {
    const firmarActaGarantia = vi.fn(() => of(undefined));
    const { fixture } = setup({
      orden: ot({ estado: 'EN_CAMINO' }),
      otApi: { firmarActaGarantia },
    });
    // Sin lienzo antes de finalizar: la firma se fuerza para probar la guarda.
    const page = fixture.componentInstance;
    page.hasFirma.set(true);

    page.registrarActa();

    expect(firmarActaGarantia).not.toHaveBeenCalled();
  });

  it('al pasar a FINALIZADA (SSE) el CTA se habilita', () => {
    const stream = new Subject<OtEstadoCambiado>();
    const getOtById = vi
      .fn()
      .mockReturnValue(of(ot({ estado: 'EN_REPARACION' })))
      .mockReturnValueOnce(of(ot({ estado: 'EN_REPARACION' })));
    const { fixture } = setup({
      otApi: { getOtById },
      sse: { abrirOtStream: vi.fn(() => stream.asObservable()) },
    });
    expect(botonActa(fixture)).toBeNull();

    getOtById.mockReturnValue(of(ot({ estado: 'FINALIZADA' })));
    stream.next({ otId: 'ot1', origen: 'EN_REPARACION', destino: 'FINALIZADA' });
    fixture.detectChanges();
    conFirma(fixture);
    fixture.detectChanges();

    expect(botonActa(fixture).disabled).toBe(false);
    expect(fixture.nativeElement.querySelector('[data-testid="acta-no-finalizada"]')).toBeNull();
  });

  it('la firma dibuja y Limpiar firma la borra', () => {
    const { fixture, ctxStub } = setup({});
    const page = fixture.componentInstance;

    page.startDrawing({ clientX: 10, clientY: 10 } as PointerEvent);
    page.draw({ clientX: 20, clientY: 20 } as PointerEvent);
    expect(page.hasFirma()).toBe(true);

    click(fixture, 'limpiar-firma');

    expect(page.hasFirma()).toBe(false);
    expect(ctxStub.clearRect).toHaveBeenCalled();
    expect(botonActa(fixture).disabled).toBe(true);
  });

  it('envía el dataURL exacto del canvas al endpoint del acta', () => {
    const firmarActaGarantia = vi.fn(() =>
      of<ActaGarantia>({
        otId: 'ot1',
        codigoVerificacion: 'CD-ACT-00000000000000AA',
        firmadaEn: '2026-11-04T15:00:00Z',
      }),
    );
    const { fixture } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();

    expect(firmarActaGarantia).toHaveBeenCalledTimes(1);
    expect(firmarActaGarantia).toHaveBeenCalledWith('ot1', FIRMA);
  });

  it('el éxito muestra el código emitido por el servidor', () => {
    const acta: ActaGarantia = {
      otId: 'ot1',
      codigoVerificacion: 'CD-ACT-9F2A7C41B0D3E5A68',
      firmadaEn: '2026-11-04T15:00:00Z',
    };
    const { fixture, toast } = setup({ otApi: { firmarActaGarantia: vi.fn(() => of(acta)) } });
    const page = conFirma(fixture);

    page.registrarActa();
    fixture.detectChanges();

    expect(page.acta()).toEqual(acta);
    expect(toast.success).toHaveBeenCalledWith('Acta registrada', expect.stringContaining('CD-ACT-9F2A7C41B0D3E5A68'));
    expect(texto(fixture)).toContain('CD-ACT-9F2A7C41B0D3E5A68');
    expect(texto(fixture)).not.toContain('CD-SEC-');
  });

  it('un 409 se traduce al copy de ciclo de vida y conserva la firma dibujada', () => {
    const firmarActaGarantia = vi.fn(() =>
      throwError(() => new ApiHttpError('Solo se puede firmar el acta de una OT FINALIZADA, estado actual: EN_REPARACION.', 409)),
    );
    const { fixture, toast, ctxStub } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();

    expect(toast.success).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith(
      'No pudimos registrar tu acta',
      'El acta ya quedó registrada o la orden no está finalizada todavía. Actualiza la pantalla para ver el estado actual.',
    );
    expect(String(toast.error.mock.calls[0]?.[1])).not.toContain('EN_REPARACION');
    expect(page.acta()).toBeNull();
    expect(page.hasFirma()).toBe(true);
    expect(ctxStub.clearRect).not.toHaveBeenCalled();
  });

  it('un 400 se traduce al copy de firma inválida', () => {
    const firmarActaGarantia = vi.fn(() =>
      throwError(() => new ApiHttpError('firma demasiado grande', 400)),
    );
    const { fixture, toast } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();

    expect(toast.error).toHaveBeenCalledWith(
      'No pudimos registrar tu acta',
      'La firma no es válida: vuelve a dibujarla y registra el acta de nuevo.',
    );
  });

  it('un 403 se traduce al copy de orden ajena', () => {
    const firmarActaGarantia = vi.fn(() =>
      throwError(() => new ApiHttpError('orden 9 ajena a usuario 7', 403)),
    );
    const { fixture, toast } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();

    expect(toast.error).toHaveBeenCalledWith(
      'No pudimos registrar tu acta',
      'Esta orden no te pertenece, así que no puedes firmar su acta.',
    );
    expect(String(toast.error.mock.calls[0]?.[1])).not.toContain('usuario 7');
  });

  it('tras un fallo la CTA vuelve a quedar habilitada (el error no traba la pantalla)', () => {
    const firmarActaGarantia = vi.fn(() =>
      throwError(() => new ApiHttpError('boom', 500)),
    );
    const { fixture } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();
    fixture.detectChanges();

    expect(page.guardando()).toBe(false);
    expect(botonActa(fixture).disabled).toBe(false);
  });

  it('un 2xx sin código se trata como fallo, no como acta registrada', () => {
    const firmarActaGarantia = vi.fn(() => of(undefined as unknown as ActaGarantia));
    const { fixture, toast } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();

    expect(toast.success).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalled();
    expect(page.acta()).toBeNull();
  });

  it('bloquea el doble envío mientras la petición está en vuelo', () => {
    const enVuelo = new Subject<ActaGarantia>();
    const firmarActaGarantia = vi.fn(() => enVuelo.asObservable());
    const { fixture } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();
    expect(page.guardando()).toBe(true);

    page.registrarActa();
    expect(firmarActaGarantia).toHaveBeenCalledTimes(1);

    enVuelo.next({
      otId: 'ot1',
      codigoVerificacion: 'CD-ACT-1111222233334444',
      firmadaEn: '2026-11-04T15:00:00Z',
    });
    enVuelo.complete();

    expect(page.guardando()).toBe(false);
    expect(page.acta()?.codigoVerificacion).toBe('CD-ACT-1111222233334444');
  });

  it('un acta ya registrada no se vuelve a firmar', () => {
    const acta: ActaGarantia = {
      otId: 'ot1',
      codigoVerificacion: 'CD-ACT-AAAAAAAABBBBBBBB',
      firmadaEn: '2026-11-04T15:00:00Z',
    };
    const firmarActaGarantia = vi.fn(() => of(acta));
    const { fixture } = setup({ otApi: { firmarActaGarantia } });
    const page = conFirma(fixture);

    page.registrarActa();
    page.registrarActa();

    expect(firmarActaGarantia).toHaveBeenCalledTimes(1);
    expect(botonActa(fixture).disabled).toBe(true);
  });

  it('si el canvas no se puede exportar, el endpoint no se llama y se avisa', () => {
    const firmarActaGarantia = vi.fn(() =>
      of<ActaGarantia>({
        otId: 'ot1',
        codigoVerificacion: 'CD-ACT-00000000000000BB',
        firmadaEn: '2026-11-04T15:00:00Z',
      }),
    );
    const { fixture, toast } = setup({ otApi: { firmarActaGarantia } });
    dataUrlExportado = '';
    const page = conFirma(fixture);

    page.registrarActa();

    expect(firmarActaGarantia).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalled();
    expect(toast.success).not.toHaveBeenCalled();
  });

  it('si toDataURL lanza (canvas contaminado), el endpoint no se llama y se avisa', () => {
    const firmarActaGarantia = vi.fn(() =>
      of<ActaGarantia>({
        otId: 'ot1',
        codigoVerificacion: 'CD-ACT-00000000000000CC',
        firmadaEn: '2026-11-04T15:00:00Z',
      }),
    );
    const { fixture, toast, toDataURLSpy } = setup({ otApi: { firmarActaGarantia } });
    toDataURLSpy.mockImplementation(() => {
      throw new DOMException('tainted', 'SecurityError');
    });
    const page = conFirma(fixture);

    page.registrarActa();

    expect(firmarActaGarantia).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalled();
    expect(page.acta()).toBeNull();
  });

  it('un evento SSE recarga la OT; uno de otra OT no', () => {
    const stream = new Subject<OtEstadoCambiado>();
    const getOtById = vi.fn(() => of(ot()));
    setup({
      otApi: { getOtById },
      sse: { abrirOtStream: vi.fn(() => stream.asObservable()) },
    });

    stream.next({ otId: 'otra-ot', origen: 'EN_REPARACION', destino: 'FINALIZADA' });
    expect(getOtById).toHaveBeenCalledTimes(1);

    stream.next({ otId: 'ot1', origen: 'EN_REPARACION', destino: 'FINALIZADA' });
    expect(getOtById).toHaveBeenCalledTimes(2);
  });

  it('si el stream SSE se rinde, el poll de respaldo refresca cada 25 s', () => {
    vi.useFakeTimers();
    const getOtById = vi.fn(() => of(ot()));
    setup({
      otApi: { getOtById },
      sse: { abrirOtStream: vi.fn(() => throwError(() => new Error('stream caído'))) },
    });

    expect(getOtById).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(POLL_INTERVAL_MS);
    expect(getOtById).toHaveBeenCalledTimes(2);
  });

  it('muestra la nota de visita pendiente de pago en una OT ASIGNADA sin pago', () => {
    const { fixture } = setup({
      orden: ot({ estado: 'ASIGNADA', visitaPagada: false }),
    });

    expect(fixture.nativeElement.querySelector('.cd-desglose__estado')?.textContent).toContain(
      'Pendiente',
    );
    expect(texto(fixture)).toContain('no inicia el desplazamiento');
  });

  it('muestra la nota de visita pagada cuando el backend la reporta', () => {
    const { fixture } = setup({
      orden: ot({ estado: 'ASIGNADA', visitaPagada: true }),
    });

    expect(fixture.nativeElement.querySelector('.cd-desglose__estado')?.textContent).toContain(
      'Pagada',
    );
    expect(texto(fixture)).toContain('ya puede desplazarse');
  });

  it('el desglose es el componente compartido cd-desglose', () => {
    const { fixture } = setup({});

    expect(fixture.nativeElement.querySelector('cd-desglose .cd-desglose__total')).not.toBeNull();
  });

  it('el CTA del acta vive en el footer fijo', () => {
    const { fixture } = setup({});

    const cta = fixture.nativeElement.querySelector('[data-testid="registrar-acta"]') as HTMLElement;
    expect(cta.closest('ion-footer.cd-footer')).not.toBeNull();
  });

  it('el CTA inferior vuelve al seguimiento de la OT', () => {
    const { fixture, navigate } = setup({});

    click(fixture, 'volver-ot');

    expect(navigate).toHaveBeenCalledWith(['/cliente/ot', 'ot1']);
  });
});

describe('Pago y acta: deslizar para recargar', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('tiene el indicador en la pantalla', () => {
    const { fixture } = setup();
    expect(fixture.nativeElement.querySelector('ion-refresher[slot="fixed"]')).not.toBeNull();
  });

  it('trae los datos nuevos', () => {
    const contexto = setup();
    const { fixture } = contexto;
    contexto.api.getOtById.mockReturnValue(of(ot({ codigo: 'OT-NUEVA' })));
    fixture.componentInstance.recargar().subscribe();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('OT-NUEVA');
  });

  it('si falla, entrega el error y conserva lo que se ve', () => {
    const contexto = setup();
    const { fixture } = contexto;
    contexto.api.getOtById.mockReturnValue(throwError(() => new ApiHttpError('boom', 500)));
    const error = vi.fn();
    fixture.componentInstance.recargar().subscribe({ error });
    fixture.detectChanges();
    expect(error).toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="ot-error"]')).toBeNull();
  });
});

describe('deslizar tras fallar la carga inicial', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('recupera la orden y quita el aviso de error', () => {
    const getOtById = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new ApiHttpError('boom', 500)))
      .mockReturnValue(of(ot({ codigo: 'OT-RECUPERADA' })));
    const { fixture } = setup({ otApi: { getOtById } });

    fixture.componentInstance.recargar().subscribe();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="ot-error"]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('OT-RECUPERADA');
  });
});

describe('pago y acta: el total primero', () => {
  afterEach(() => TestBed.resetTestingModule());

  const nodo = (f: { nativeElement: HTMLElement }, id: string) =>
    f.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;
  const precede = (a: HTMLElement, b: HTMLElement) =>
    !!(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING);

  it('el total del servicio va antes del desglose', () => {
    const { fixture } = setup({
      orden: ot({
        tarifaVisita: 30000,
        presupuesto: { aprobado: true, total: 200000, manoObra: 200000, repuestos: 0 },
      }),
    });
    const dato = nodo(fixture, 'dato-dominante')!;

    expect(dato.textContent).toContain('Total del servicio');
    expect(dato.textContent).toContain('230.000');
    expect(precede(dato, nodo(fixture, 'costo-visita')!)).toBe(true);
  });

  it('sin presupuesto dice «Por confirmar» y habla en tuteo', () => {
    const { fixture } = setup({ orden: ot({ presupuesto: undefined, tarifaVisita: 30000 }) });

    expect(nodo(fixture, 'dato-dominante')!.textContent).toContain('Por confirmar');
    expect(fixture.nativeElement.textContent).toContain('Dibuja tu firma aquí');
    expect(fixture.nativeElement.textContent).not.toContain('Dibujá');
  });
});

describe('firma con la orden que llega después', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('se puede firmar aunque el lienzo aparezca tras la respuesta del servidor', () => {
    const respuesta = new Subject<OtResponse>();
    const { fixture, ctxStub } = setup({ otApi: { getOtById: vi.fn(() => respuesta) } });

    respuesta.next(ot({ estado: 'FINALIZADA' }));
    fixture.detectChanges();
    const lienzo = fixture.nativeElement.querySelector('[data-testid="firma-canvas"]') as HTMLElement;
    for (const tipo of ['pointerdown', 'pointermove', 'pointerup']) {
      lienzo.dispatchEvent(new MouseEvent(tipo, { clientX: 10, clientY: 10 }));
    }

    expect(ctxStub.lineTo).toHaveBeenCalled();
  });
});

describe('pago y acta: detalles', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('no deja recargar mientras se está firmando', () => {
    const { fixture } = setup({ orden: ot({ estado: 'FINALIZADA' }) });
    const indicador = () =>
      fixture.nativeElement.querySelector('ion-refresher') as HTMLElement & { disabled?: boolean };
    const lienzo = fixture.nativeElement.querySelector('[data-testid="firma-canvas"]') as HTMLElement;

    lienzo.dispatchEvent(new MouseEvent('pointerdown', { clientX: 5, clientY: 5 }));
    fixture.detectChanges();
    expect(indicador().disabled).toBe(true);

    lienzo.dispatchEvent(new MouseEvent('pointerup'));
    fixture.detectChanges();
    expect(indicador().disabled).toBe(false);
  });

  it('el desglose usa la misma etiqueta que el total grande', () => {
    const { fixture } = setup();

    expect(fixture.nativeElement.textContent).not.toContain('Total a pagar');
  });
});

describe('pago y acta según el estado real', () => {
  afterEach(() => TestBed.resetTestingModule());

  const buscar = (fixture: { nativeElement: HTMLElement }, id: string) =>
    fixture.nativeElement.querySelector(`[data-testid="${id}"]`);

  it('un acta firmada antes se muestra con su código y no se vuelve a firmar', () => {
    const { fixture } = setup({
      orden: ot({ actaFirmada: true, actaCodigoVerificacion: 'CD-ACT-123' }),
    });

    expect(buscar(fixture, 'acta-codigo')?.textContent).toContain('CD-ACT-123');
    expect(texto(fixture)).not.toContain('Sin acta registrada');
    expect(botonActa(fixture).disabled).toBe(true);
    expect(buscar(fixture, 'firma-canvas')).toBeNull();
  });

  it('una orden finalizada no habla de desplazamiento y dice que se cobró', () => {
    const { fixture } = setup({ orden: ot({ visitaPagada: true }) });

    expect(texto(fixture)).not.toContain('desplazamiento');
    expect(texto(fixture)).toContain('Cobro registrado al finalizar el servicio');
  });

  it('una orden cancelada no muestra total del servicio ni acta', () => {
    const { fixture } = setup({ orden: ot({ estado: 'CANCELADA', presupuesto: undefined }) });

    expect(buscar(fixture, 'orden-cancelada')?.textContent).toContain('se canceló');
    expect(buscar(fixture, 'costo-total')).toBeNull();
    expect(buscar(fixture, 'acta-clausula')).toBeNull();
    expect(buscar(fixture, 'registrar-acta')).toBeNull();
    expect(texto(fixture)).not.toContain('Por confirmar');
  });
});

describe('pago con la visita ya pagada', () => {
  afterEach(() => TestBed.resetTestingModule());

  const saldo = (overrides: Partial<OtResponse>) => {
    TestBed.resetTestingModule();
    const { fixture } = setup({ orden: ot({ estado: 'EN_REPARACION', tarifaVisita: 30000, ...overrides }) });
    return (fixture.nativeElement as HTMLElement).querySelector('[data-testid="saldo-por-pagar"]')
      ?.textContent;
  };

  it('descuenta la visita del saldo solo cuando ya se pagó', () => {
    expect(saldo({ visitaPagada: true })).toContain('Por pagar');
    expect(saldo({ visitaPagada: true })).toContain('350.000');
    expect(saldo({ visitaPagada: false })).toBeUndefined();
  });

  it('finalizada habla del saldo sin afirmar cuánto se cobró', () => {
    expect(saldo({ estado: 'FINALIZADA', visitaPagada: true })).toContain('Saldo sin la visita');
  });
});
