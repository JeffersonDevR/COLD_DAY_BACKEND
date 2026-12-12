import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { provideIonicAngular } from '@ionic/angular';
import { Observable, of, Subject, throwError } from 'rxjs';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { DocumentoTecnico, LiquidacionResponse, TecnicoResponse } from '@core/models/common.models';
import { LiquidacionApi } from '@core/service/liquidacion-api';
import { TecnicosApi } from '@core/service/tecnicos-api';
import { MobileToastService } from '../../core/toast.service';
import { LiquidacionesTecnicoPage } from './liquidaciones-tecnico.page';

function liquidacion(overrides: Partial<LiquidacionResponse> = {}): LiquidacionResponse {
  return {
    id: 'L-1',
    otId: 'OT-UUID',
    otCodigo: 'OT-2026-0001',
    tecnicoId: 'T-1',
    montoServicio: 100_000,
    comision: 15_000,
    estado: 'PENDIENTE_CONSIGNACION',
    medioPago: 'EFECTIVO',
    fechaRegistro: '2026-11-01T10:00:00Z',
    ...overrides,
  };
}

function setup({
  lista = [] as LiquidacionResponse[],
  falla = false,
  sinPerfil = false,
  documentos = [] as DocumentoTecnico[],
  estadoTecnico = 'PENDIENTE' as TecnicoResponse['estadoValidacion'],
} = {}) {
  const tecnicosApi = {
    getMiPerfil: vi.fn(() =>
      sinPerfil ? of(undefined) : of({ id: 'T-1', estadoValidacion: estadoTecnico } as TecnicoResponse),
    ),
    getMisDocumentos: vi.fn(() => of(documentos)),
    subirDocumento: vi.fn(() => of(undefined)),
    declararDocumento: vi.fn(
      (): Observable<DocumentoTecnico> =>
        of({ id: 'DOC-9', tipo: 'CEDULA', nombre: 'CEDULA', estadoValidacion: 'PENDIENTE', tieneArchivo: false }),
    ),
    getMiArchivoDocumento: vi.fn(
      (_id: string) => of({ url: 'https://bucket.test/a.pdf?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' }),
    ),
    subirArchivoDocumento: vi.fn(
      (_id: string, _archivo: File): Observable<DocumentoTecnico> =>
        of({ id: 'DOC-9', tipo: 'CEDULA', nombre: 'CEDULA', estadoValidacion: 'PENDIENTE', tieneArchivo: true }),
    ),
  };
  const toast = { success: vi.fn(), info: vi.fn(), warning: vi.fn(), error: vi.fn() };
  const liquidacionApi = {
    getLiquidacionesPorTecnico: vi.fn(() =>
      falla ? throwError(() => new Error('sin red')) : of(lista),
    ),
    subirComprobante: vi.fn(() => of(undefined)),
    getMiArchivoComprobante: vi.fn(
      (_id: string) => of({ url: 'https://bucket.test/c.jpg?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' }),
    ),
    subirArchivoComprobante: vi.fn(
      (_id: string, _archivo: File): Observable<LiquidacionResponse> => of(liquidacion({ tieneArchivo: true })),
    ),
  };

  TestBed.configureTestingModule({
    imports: [LiquidacionesTecnicoPage],
    providers: [
      provideIonicAngular(),
      provideHttpClient(),
      provideRouter([]),
      { provide: TecnicosApi, useValue: tecnicosApi },
      { provide: LiquidacionApi, useValue: liquidacionApi },
      { provide: MobileToastService, useValue: toast },
    ],
  });

  const fixture: ComponentFixture<LiquidacionesTecnicoPage> =
    TestBed.createComponent(LiquidacionesTecnicoPage);
  fixture.detectChanges();
  return { fixture, tecnicosApi, liquidacionApi, toast };
}

function texto(fixture: ComponentFixture<LiquidacionesTecnicoPage>): string {
  return (fixture.nativeElement.textContent as string) ?? '';
}

describe('LiquidacionesTecnicoPage (B5)', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('pide las liquidaciones del técnico autenticado, sin enviar un id', () => {
    const { liquidacionApi } = setup({ lista: [liquidacion()] });

    expect(liquidacionApi.getLiquidacionesPorTecnico).toHaveBeenCalledWith('T-1');
  });

  it('suma solo la comisión pendiente de consignar', () => {
    const { fixture } = setup({
      lista: [
        liquidacion({ id: 'L-1', comision: 15_000 }),
        liquidacion({ id: 'L-2', comision: 9_000 }),
        liquidacion({ id: 'L-3', estado: 'EN_VERIFICACION', comision: 30_000 }),
        liquidacion({ id: 'L-4', estado: 'APROBADA', comision: 12_000 }),
      ],
    });

    expect(fixture.componentInstance.porConsignar()).toBe(24_000);
    expect(texto(fixture)).toContain('24.000');
  });

  it('muestra el estado vacío cuando no hay liquidaciones', () => {
    const { fixture } = setup();

    expect(fixture.nativeElement.querySelector('[data-testid="liquidaciones-vacio"]')).toBeTruthy();
  });

  it('lista cada liquidación con su código de OT y su comisión', () => {
    const { fixture } = setup({ lista: [liquidacion()] });

    const textoPantalla = texto(fixture);
    expect(textoPantalla).toContain('OT-2026-0001');
    expect(textoPantalla).toContain('15.000');
    expect(textoPantalla).toContain('Pendiente de consignación');
  });

  it('muestra el motivo cuando la liquidación fue rechazada', () => {
    const { fixture } = setup({
      lista: [
        liquidacion({
          id: 'L-9',
          estado: 'RECHAZADA',
          motivoRechazo: 'El comprobante no coincide con el monto.',
        }),
      ],
    });

    expect(texto(fixture)).toContain('El comprobante no coincide con el monto.');
  });

  it('ofrece reintentar cuando la carga falla', () => {
    const { fixture } = setup({ falla: true });

    expect(fixture.nativeElement.querySelector('[data-testid="liquidaciones-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="reintentar-liquidaciones"]')).toBeTruthy();
  });

  it('sin perfil de técnico el resultado es el estado de error, no una lista vacía silenciosa', () => {
    const { fixture } = setup({ sinPerfil: true });

    expect(fixture.componentInstance.fallo()).toBe(true);
  });

  it('agrupa los documentos con las liquidaciones (tab Gestión)', () => {
    const { fixture } = setup({
      documentos: [
        {
          id: 'd1',
          tipo: 'MATRICULA_CONTE',
          nombre: 'Matrícula CONTE',
          estadoValidacion: 'APROBADO',
        },
      ],
    });

    expect(texto(fixture)).toContain('Gestión');
    expect(texto(fixture)).toContain('Liquidaciones');
    expect(texto(fixture)).toContain('Documentos');
    expect(texto(fixture)).toContain('Matrícula CONTE');
    expect(texto(fixture)).not.toContain('Sube o renueva documentos desde la web.');
  });

  it('muestra el estado vacío de documentos', () => {
    const { fixture } = setup({ documentos: [] });
    expect(fixture.nativeElement.querySelector('[data-testid="documentos-vacio"]')).toBeTruthy();
  });

  it('usa la etiqueta canónica del documento cuando no trae nombre', () => {
    const { fixture } = setup({
      documentos: [
        { id: 'd2', tipo: 'MATRICULA_CONTE', estadoValidacion: 'PENDIENTE' } as DocumentoTecnico,
      ],
    });
    expect(texto(fixture)).toContain('Matrícula CONTE');
  });

  it('cada liquidación es su propia tarjeta', () => {
    const { fixture } = setup({
      lista: [liquidacion({ id: 'L-1' }), liquidacion({ id: 'L-2' }), liquidacion({ id: 'L-3' })],
    });

    const tarjetas = [...fixture.nativeElement.querySelectorAll('[data-testid^="liquidacion-"]')] as HTMLElement[];
    expect(tarjetas).toHaveLength(3);
    for (const tarjeta of tarjetas) {
      expect(tarjeta.tagName).toBe('ARTICLE');
      expect(tarjeta.classList.contains('cd-card')).toBe(true);
      expect(tarjeta.classList.contains('cd-liq')).toBe(true);
    }
  });

  it('la comisión es el dato principal y la fecha y el medio van en la línea de meta', () => {
    const { fixture } = setup({ lista: [liquidacion({ id: 'L-1', comision: 22_500 })] });

    const comision = fixture.nativeElement.querySelector('[data-testid="comision-L-1"]') as HTMLElement;
    const meta = fixture.nativeElement.querySelector('[data-testid="meta-L-1"]') as HTMLElement;
    expect(comision.textContent).toContain('$ 22.500');
    expect(meta.textContent).toContain('2026');
    expect(meta.textContent).toContain('Efectivo');
  });

  it('la fecha no usa la clase que capitaliza (evita "10 De Oct")', () => {
    const { fixture } = setup({ lista: [liquidacion({ id: 'L-1' })] });

    const meta = fixture.nativeElement.querySelector('[data-testid="meta-L-1"]') as HTMLElement;
    expect(meta.classList.contains('cd-liq__meta')).toBe(true);
    expect(meta.classList.contains('cd-ot__categoria')).toBe(false);
  });

  it('una liquidación sin datos opcionales no pinta undefined ni Invalid Date', () => {
    const { fixture } = setup({
      lista: [
        liquidacion({
          id: 'L-5',
          otCodigo: undefined,
          medioPago: undefined as unknown as LiquidacionResponse['medioPago'],
          fechaRegistro: undefined as unknown as string,
        }),
      ],
    });

    const tarjeta = fixture.nativeElement.querySelector('[data-testid="liquidacion-L-5"]') as HTMLElement;
    expect(tarjeta.textContent).toContain('Servicio');
    expect(tarjeta.textContent).toContain('—');
    expect(tarjeta.textContent).not.toContain('undefined');
    expect(tarjeta.textContent).not.toContain('Invalid Date');
  });

  it('el motivo de rechazo vive dentro de su tarjeta', () => {
    const { fixture } = setup({
      lista: [liquidacion({ id: 'L-9', estado: 'RECHAZADA', motivoRechazo: 'No coincide.' })],
    });

    const motivo = fixture.nativeElement.querySelector('[data-testid="motivo-L-9"]') as HTMLElement;
    expect(motivo.closest('article')).toBe(
      fixture.nativeElement.querySelector('[data-testid="liquidacion-L-9"]'),
    );
  });

  it('cada documento es su propia tarjeta', () => {
    const { fixture } = setup({
      documentos: [
        { id: 'd1', tipo: 'MATRICULA_CONTE', nombre: 'Matrícula CONTE', estadoValidacion: 'APROBADO' },
      ],
    });

    const tarjeta = fixture.nativeElement.querySelector('[data-testid="documento-d1"]') as HTMLElement;
    expect(tarjeta.classList.contains('cd-card')).toBe(true);
  });

  describe('jerarquía de Gestión', () => {
    function iso(diasDesdeHoy: number): string {
      const f = new Date();
      f.setDate(f.getDate() + diasDesdeHoy);
      return `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, '0')}-${String(f.getDate()).padStart(2, '0')}`;
    }

    const q = (fixture: ComponentFixture<LiquidacionesTecnicoPage>, id: string) =>
      fixture.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

    // Cambio de comportamiento: el dinero va primero y es la vista por defecto (segmento Comisiones).
    it('las comisiones van antes que los documentos', () => {
      const { fixture } = setup({ lista: [liquidacion()] });
      const docs = q(fixture, 'seccion-documentos')!;
      const liqs = q(fixture, 'seccion-liquidaciones')!;

      expect(docs).not.toBeNull();
      expect(liqs).not.toBeNull();
      expect(liqs.compareDocumentPosition(docs) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it('las liquidaciones arrancan plegadas y se abren con el encabezado', () => {
      const { fixture } = setup({ lista: [liquidacion()] });
      const toggle = q(fixture, 'liquidaciones-toggle') as HTMLButtonElement;
      const contenido = q(fixture, 'liquidaciones-contenido')!;

      expect(toggle.getAttribute('aria-expanded')).toBe('false');
      expect(contenido.hasAttribute('hidden')).toBe(true);

      toggle.click();
      fixture.detectChanges();

      expect(toggle.getAttribute('aria-expanded')).toBe('true');
      expect(q(fixture, 'liquidaciones-contenido')!.hasAttribute('hidden')).toBe(false);
    });

    // El monto por consignar ya lo dice el aviso de arriba (UI-L3: un estado, una vez).
    it('el encabezado plegado resume el historial, sin repetir el monto del aviso', () => {
      const { fixture } = setup({
        lista: [
          liquidacion({ id: 'L-1', comision: 15_000 }),
          liquidacion({ id: 'L-2', estado: 'EN_VERIFICACION' }),
        ],
      });

      const resumen = q(fixture, 'liquidaciones-resumen')!.textContent ?? '';
      expect(resumen).not.toContain('15.000');
      expect(resumen).toContain('1 en verificación');
    });

    it('la consignación activa se ve arriba, sin abrir el historial', () => {
      const { fixture } = setup({
        lista: [
          liquidacion({ id: 'L-viejo', estado: 'APROBADA', fechaRegistro: '2026-10-01T10:00:00Z' }),
          liquidacion({ id: 'L-revision', estado: 'EN_VERIFICACION', fechaRegistro: '2026-10-15T10:00:00Z' }),
          liquidacion({ id: 'L-activa', fechaRegistro: '2026-11-20T10:00:00Z' }),
        ],
      });
      const porConsignar = q(fixture, 'seccion-por-consignar')!;
      const historial = q(fixture, 'liquidaciones-contenido')!;

      expect(porConsignar.querySelector('[data-testid="liquidacion-L-activa"]')).not.toBeNull();
      expect(porConsignar.querySelector('[data-testid="enviar-referencia-L-activa"]')).not.toBeNull();
      expect(historial.querySelector('[data-testid="liquidacion-L-activa"]')).toBeNull();
      // El historial va de lo que se revisa a lo aprobado.
      const ids = [...historial.querySelectorAll('[data-testid^="liquidacion-"]')].map((n) =>
        n.getAttribute('data-testid'),
      );
      expect(ids).toEqual(['liquidacion-L-revision', 'liquidacion-L-viejo']);
    });

    it('sin nada por consignar no pinta la sección de arriba', () => {
      const { fixture } = setup({ lista: [liquidacion({ estado: 'APROBADA' })] });

      expect(q(fixture, 'seccion-por-consignar')).toBeNull();
    });

    it('la deuda por consignar se resume fuera del plegable: bloquea tomar servicios y no se esconde', () => {
      const { fixture } = setup({ lista: [liquidacion({ comision: 15_000 })] });
      const aviso = q(fixture, 'resumen-consignacion');

      expect(aviso).not.toBeNull();
      expect(aviso!.textContent).toContain('15.000');
      expect(q(fixture, 'liquidaciones-contenido')!.contains(aviso)).toBe(false);
    });

    it('sin deuda no hay aviso de consignación', () => {
      const { fixture } = setup({ lista: [liquidacion({ estado: 'APROBADA' })] });

      expect(q(fixture, 'resumen-consignacion')).toBeNull();
    });

    it('avisa arriba cuando hay documentos vencidos o por vencer', () => {
      const { fixture } = setup({
        documentos: [
          { id: 'a', tipo: 'CEDULA', nombre: 'Cédula', estadoValidacion: 'APROBADO', fechaVencimiento: iso(-5) },
          { id: 'b', tipo: 'RUT', nombre: 'RUT', estadoValidacion: 'APROBADO', fechaVencimiento: iso(12) },
          { id: 'c', tipo: 'OTRO', nombre: 'Otro', estadoValidacion: 'APROBADO', fechaVencimiento: iso(400) },
        ],
      });

      const aviso = q(fixture, 'aviso-documentos')!;
      expect(aviso).not.toBeNull();
      expect(aviso.textContent).toContain('1 vencido');
      expect(aviso.textContent).toContain('1 por vencer');
    });

    it('con los documentos al día no hay aviso', () => {
      const { fixture } = setup({
        documentos: [
          { id: 'a', tipo: 'CEDULA', nombre: 'Cédula', estadoValidacion: 'APROBADO', fechaVencimiento: iso(400) },
        ],
      });

      expect(q(fixture, 'aviso-documentos')).toBeNull();
    });
  });

  describe('declarar documentos desde la app', () => {
    const q = (fixture: ComponentFixture<LiquidacionesTecnicoPage>, id: string) =>
      fixture.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

    it('el formulario está oculto hasta tocar Declarar documento', () => {
      const { fixture } = setup();

      expect(q(fixture, 'documento-form')).toBeNull();
      (q(fixture, 'declarar-documento') as HTMLButtonElement).click();
      fixture.detectChanges();

      expect(q(fixture, 'documento-form')).not.toBeNull();
    });

    it('declara el documento del técnico autenticado y recarga la lista', () => {
      const { fixture, tecnicosApi, toast } = setup();
      fixture.componentInstance.declararDocumento({
        tipo: 'CEDULA',
        fechaExpedicion: '2026-01-10',
        fechaVencimiento: '2030-01-10',
      });

      expect(tecnicosApi.subirDocumento).toHaveBeenCalledWith('T-1', 'CEDULA', '', '2026-01-10', '2030-01-10');
      expect(tecnicosApi.getMisDocumentos).toHaveBeenCalledTimes(2);
      expect(toast.success).toHaveBeenCalled();
    });

    it('si falla, avisa con el error y deja el formulario abierto', () => {
      const { fixture, tecnicosApi, toast } = setup();
      tecnicosApi.subirDocumento.mockReturnValueOnce(throwError(() => new Error('sin red')));
      fixture.componentInstance.mostrarFormulario.set(true);

      fixture.componentInstance.declararDocumento({ tipo: 'RUT', fechaExpedicion: '2026-01-10' });

      expect(toast.error).toHaveBeenCalled();
      expect(fixture.componentInstance.mostrarFormulario()).toBe(true);
    });

    describe('archivos', () => {
      const pdf = () => new File(['x'], 'cedula.pdf', { type: 'application/pdf' });
      const declaracion = (archivo?: File) => ({
        tipo: 'CEDULA', fechaExpedicion: '2026-01-10', fechaVencimiento: '2030-01-10', archivo,
      });

      it('declara con archivo: crea el documento y le sube el archivo (sin pasar por el flujo antiguo)', () => {
        const { fixture, tecnicosApi, toast } = setup();
        const archivo = pdf();

        fixture.componentInstance.declararDocumento(declaracion(archivo));

        expect(tecnicosApi.declararDocumento).toHaveBeenCalledWith('T-1', 'CEDULA', '2026-01-10', '2030-01-10');
        expect(tecnicosApi.subirArchivoDocumento).toHaveBeenCalledWith('DOC-9', archivo);
        expect(tecnicosApi.subirDocumento).not.toHaveBeenCalled();
        expect(toast.success).toHaveBeenCalledTimes(1);
        expect(fixture.componentInstance.guardandoDocumento()).toBe(false);
      });

      it('si la subida falla el documento queda declarado sin archivo y se avisa (sin duplicarlo)', () => {
        const { fixture, tecnicosApi, toast } = setup();
        tecnicosApi.subirArchivoDocumento.mockReturnValue(throwError(() => new ApiHttpError('sin bucket', 503)));
        fixture.componentInstance.mostrarFormulario.set(true);

        fixture.componentInstance.declararDocumento(declaracion(pdf()));

        expect(tecnicosApi.declararDocumento).toHaveBeenCalledTimes(1);
        expect(toast.error).toHaveBeenCalledWith('Documento declarado, pero no se subió el archivo', expect.any(String));
        expect(tecnicosApi.getMisDocumentos.mock.calls.length).toBeGreaterThan(1);
        expect(fixture.componentInstance.mostrarFormulario()).toBe(false);
        expect(fixture.componentInstance.guardandoDocumento()).toBe(false);
      });

      it('si no se pudo declarar no sube nada y deja el formulario abierto', () => {
        const { fixture, tecnicosApi, toast } = setup();
        tecnicosApi.declararDocumento.mockReturnValue(throwError(() => new Error('sin red')));
        fixture.componentInstance.mostrarFormulario.set(true);

        fixture.componentInstance.declararDocumento(declaracion(pdf()));

        expect(tecnicosApi.subirArchivoDocumento).not.toHaveBeenCalled();
        expect(toast.error).toHaveBeenCalledWith('No se pudo declarar el documento', expect.any(String));
        expect(fixture.componentInstance.mostrarFormulario()).toBe(true);
      });

      it('«Adjuntar archivo» sube al documento elegido, recarga y avisa', () => {
        const { fixture, tecnicosApi, toast } = setup();
        const archivo = pdf();
        const antes = tecnicosApi.getMisDocumentos.mock.calls.length;

        fixture.componentInstance.adjuntarArchivoDocumento({ id: 'DOC-5', archivo });

        expect(tecnicosApi.subirArchivoDocumento).toHaveBeenCalledWith('DOC-5', archivo);
        expect(tecnicosApi.getMisDocumentos.mock.calls.length).toBeGreaterThan(antes);
        expect(toast.success).toHaveBeenCalledWith('Archivo adjuntado', expect.any(String));
        expect(fixture.componentInstance.adjuntandoDocumento()).toBeNull();
      });

      it('un segundo toque mientras sube no repite la petición; si falla avisa y libera', () => {
        const { fixture, tecnicosApi, toast } = setup();
        const pendiente = new Subject<DocumentoTecnico>();
        tecnicosApi.subirArchivoDocumento.mockReturnValue(pendiente);

        fixture.componentInstance.adjuntarArchivoDocumento({ id: 'DOC-5', archivo: pdf() });
        fixture.componentInstance.adjuntarArchivoDocumento({ id: 'DOC-5', archivo: pdf() });
        expect(tecnicosApi.subirArchivoDocumento).toHaveBeenCalledTimes(1);

        pendiente.error(new ApiHttpError('ya aprobada', 409));
        expect(toast.error).toHaveBeenCalledWith('No se pudo adjuntar el archivo', expect.any(String));
        expect(fixture.componentInstance.adjuntandoDocumento()).toBeNull();
      });

      it('la lista dice qué documentos tienen archivo; con la cuenta aprobada ya no se reemplaza', () => {
        const docs = [
          { id: 'D1', tipo: 'CEDULA', nombre: 'c', estadoValidacion: 'PENDIENTE', tieneArchivo: true },
          { id: 'D2', tipo: 'RUT', nombre: 'r', estadoValidacion: 'PENDIENTE', tieneArchivo: false },
        ] as DocumentoTecnico[];
        const pendiente = setup({ documentos: docs });
        expect(texto(pendiente.fixture)).toContain('Archivo cargado');
        expect(texto(pendiente.fixture)).toContain('Sin archivo');
        expect(texto(pendiente.fixture)).toContain('Reemplazar archivo');
        TestBed.resetTestingModule();

        const aprobado = setup({ documentos: docs, estadoTecnico: 'APROBADO' });
        expect(texto(aprobado.fixture)).not.toContain('Reemplazar archivo');
        expect(texto(aprobado.fixture)).toContain('Adjuntar archivo');
      });

      it('ya no dice que el archivo no se sube', () => {
        const { fixture } = setup();
        fixture.componentInstance.mostrarFormulario.set(true);
        fixture.detectChanges();

        expect(texto(fixture)).not.toContain('Todavía no se sube el archivo');
      });
    });

    it('sin fecha de expedición no llama al backend', () => {
      const { fixture, tecnicosApi } = setup();

      fixture.componentInstance.declararDocumento({ tipo: 'RUT' });

      expect(tecnicosApi.subirDocumento).not.toHaveBeenCalled();
    });
  });
});

describe('enviar la referencia de la consignación', () => {
  afterEach(() => TestBed.resetTestingModule());

  const nodo = (f: { nativeElement: HTMLElement }, id: string) =>
    f.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

  it('solo las pendientes y las rechazadas piden referencia', () => {
    const { fixture } = setup({
      lista: [
        liquidacion({ id: 'p' }),
        liquidacion({ id: 'r', estado: 'RECHAZADA' }),
        liquidacion({ id: 'v', estado: 'EN_VERIFICACION' }),
        liquidacion({ id: 'a', estado: 'APROBADA' }),
      ],
    });

    expect(nodo(fixture, 'referencia-p')).not.toBeNull();
    expect(nodo(fixture, 'referencia-r')).not.toBeNull();
    expect(nodo(fixture, 'referencia-v')).toBeNull();
    expect(nodo(fixture, 'referencia-a')).toBeNull();
  });

  it('sin referencia no se envía', () => {
    const { fixture, liquidacionApi } = setup({ lista: [liquidacion()] });
    fixture.componentInstance.escribirReferencia('L-1', '   ');

    fixture.componentInstance.enviarReferencia(liquidacion());

    expect(liquidacionApi.subirComprobante).not.toHaveBeenCalled();
  });

  it('la envía, recarga y lo confirma (el comprobante ya estaba cargado)', () => {
    const conArchivo = liquidacion({ tieneArchivo: true });
    const { fixture, liquidacionApi, toast } = setup({ lista: [conArchivo] });
    fixture.componentInstance.escribirReferencia('L-1', ' TRX-123 ');

    fixture.componentInstance.enviarReferencia(conArchivo);

    expect(liquidacionApi.subirComprobante).toHaveBeenCalledWith('L-1', 'TRX-123', 'TRX-123');
    expect(liquidacionApi.getLiquidacionesPorTecnico).toHaveBeenCalledTimes(2);
    expect(toast.success).toHaveBeenCalled();
  });

  it('si falla conserva lo escrito y avisa', () => {
    const conArchivo = liquidacion({ tieneArchivo: true });
    const { fixture, liquidacionApi, toast } = setup({ lista: [conArchivo] });
    liquidacionApi.subirComprobante.mockReturnValue(throwError(() => new Error('sin red')));
    fixture.componentInstance.escribirReferencia('L-1', 'TRX-9');

    fixture.componentInstance.enviarReferencia(conArchivo);

    expect(fixture.componentInstance.referenciaDe('L-1')).toBe('TRX-9');
    expect(toast.error).toHaveBeenCalled();
  });

  it('el aviso ya no manda a la web', () => {
    const { fixture } = setup({ lista: [liquidacion()] });

    expect(texto(fixture)).toContain('Enviar comprobante');
    expect(texto(fixture)).not.toContain('en la web');
  });
});

describe('consignación con archivo (comprobante + referencia)', () => {
  afterEach(() => TestBed.resetTestingModule());

  const jpg = () => new File(['x'], 'consignacion.jpg', { type: 'image/jpeg' });
  const nodo = (f: { nativeElement: HTMLElement }, id: string) =>
    f.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

  it('las pendientes y rechazadas ofrecen adjuntar el comprobante; las demás no', () => {
    const { fixture } = setup({
      lista: [liquidacion({ id: 'p' }), liquidacion({ id: 'r', estado: 'RECHAZADA' }), liquidacion({ id: 'v', estado: 'EN_VERIFICACION' })],
    });

    expect(nodo(fixture, 'comprobante-p')).not.toBeNull();
    expect(nodo(fixture, 'comprobante-r')).not.toBeNull();
    expect(nodo(fixture, 'comprobante-v')).toBeNull();
  });

  it('exige el archivo y la referencia: con uno solo no se envía nada', () => {
    const { fixture, liquidacionApi } = setup({ lista: [liquidacion()] });

    fixture.componentInstance.escribirReferencia('L-1', 'TRX-1');
    fixture.componentInstance.enviarReferencia(liquidacion());
    expect(liquidacionApi.subirArchivoComprobante).not.toHaveBeenCalled();
    expect(liquidacionApi.subirComprobante).not.toHaveBeenCalled();

    fixture.componentInstance.escribirReferencia('L-1', '');
    fixture.componentInstance.elegirComprobante('L-1', jpg());
    fixture.componentInstance.enviarReferencia(liquidacion());
    expect(liquidacionApi.subirArchivoComprobante).not.toHaveBeenCalled();
    expect(liquidacionApi.subirComprobante).not.toHaveBeenCalled();
  });

  it('sube primero el archivo y solo si sale bien envía la referencia', () => {
    const { fixture, liquidacionApi, toast } = setup({ lista: [liquidacion()] });
    const archivo = jpg();
    fixture.componentInstance.escribirReferencia('L-1', ' TRX-1 ');
    fixture.componentInstance.elegirComprobante('L-1', archivo);

    fixture.componentInstance.enviarReferencia(liquidacion());

    expect(liquidacionApi.subirArchivoComprobante).toHaveBeenCalledWith('L-1', archivo);
    expect(liquidacionApi.subirComprobante).toHaveBeenCalledWith('L-1', 'TRX-1', 'TRX-1');
    expect(liquidacionApi.subirArchivoComprobante.mock.invocationCallOrder[0])
      .toBeLessThan(liquidacionApi.subirComprobante.mock.invocationCallOrder[0]);
    expect(toast.success).toHaveBeenCalled();
    expect(fixture.componentInstance.archivoDe('L-1')).toBeNull();
    expect(fixture.componentInstance.enviando()).toBeNull();
  });

  it('si el archivo falla no se envía la referencia y se conserva todo para reintentar', () => {
    const { fixture, liquidacionApi, toast } = setup({ lista: [liquidacion()] });
    liquidacionApi.subirArchivoComprobante.mockReturnValue(throwError(() => new ApiHttpError('sin bucket', 503)));
    const archivo = jpg();
    fixture.componentInstance.escribirReferencia('L-1', 'TRX-1');
    fixture.componentInstance.elegirComprobante('L-1', archivo);

    fixture.componentInstance.enviarReferencia(liquidacion());

    expect(liquidacionApi.subirComprobante).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('No pudimos subir el comprobante', expect.any(String));
    expect(fixture.componentInstance.referenciaDe('L-1')).toBe('TRX-1');
    expect(fixture.componentInstance.archivoDe('L-1')).toBe(archivo);
    expect(fixture.componentInstance.enviando()).toBeNull();
  });

  it('si el archivo sube y la referencia falla, recarga y el reintento envía solo la referencia', () => {
    const { fixture, liquidacionApi, toast } = setup({ lista: [liquidacion()] });
    liquidacionApi.subirComprobante.mockReturnValueOnce(throwError(() => new Error('sin red')));
    fixture.componentInstance.escribirReferencia('L-1', 'TRX-1');
    fixture.componentInstance.elegirComprobante('L-1', jpg());
    const cargasAntes = liquidacionApi.getLiquidacionesPorTecnico.mock.calls.length;

    fixture.componentInstance.enviarReferencia(liquidacion());

    expect(toast.error).toHaveBeenCalledWith('No pudimos enviar la referencia', expect.any(String));
    expect(liquidacionApi.getLiquidacionesPorTecnico.mock.calls.length).toBeGreaterThan(cargasAntes);
    expect(fixture.componentInstance.archivoDe('L-1')).toBeNull();
    expect(fixture.componentInstance.referenciaDe('L-1')).toBe('TRX-1');

    // La liquidación recargada ya trae el archivo: el reintento no lo sube otra vez.
    fixture.componentInstance.enviarReferencia(liquidacion({ tieneArchivo: true }));
    expect(liquidacionApi.subirArchivoComprobante).toHaveBeenCalledTimes(1);
    expect(liquidacionApi.subirComprobante).toHaveBeenCalledTimes(2);
  });

  it('un doble toque no repite la secuencia', () => {
    const { fixture, liquidacionApi } = setup({ lista: [liquidacion()] });
    const pendiente = new Subject<LiquidacionResponse>();
    liquidacionApi.subirArchivoComprobante.mockReturnValue(pendiente);
    fixture.componentInstance.escribirReferencia('L-1', 'TRX-1');
    fixture.componentInstance.elegirComprobante('L-1', jpg());

    fixture.componentInstance.enviarReferencia(liquidacion());
    fixture.componentInstance.enviarReferencia(liquidacion());

    expect(liquidacionApi.subirArchivoComprobante).toHaveBeenCalledTimes(1);
  });

  it('el botón se habilita solo con archivo (elegido o ya cargado) y referencia', () => {
    const { fixture } = setup({ lista: [liquidacion()] });
    const c = fixture.componentInstance;

    expect(c.puedeEnviar(liquidacion())).toBe(false);
    c.escribirReferencia('L-1', 'TRX-1');
    expect(c.puedeEnviar(liquidacion())).toBe(false);
    expect(c.puedeEnviar(liquidacion({ tieneArchivo: true }))).toBe(true);
    c.elegirComprobante('L-1', jpg());
    expect(c.puedeEnviar(liquidacion())).toBe(true);
    c.quitarComprobante('L-1');
    expect(c.puedeEnviar(liquidacion())).toBe(false);
  });
});

describe('abrir los propios archivos (documentos y comprobante)', () => {
  afterEach(() => TestBed.resetTestingModule());

  const ventanaFalsa = () => ({ location: { href: 'about:blank' }, opener: {} as unknown, close: vi.fn() });
  const docConArchivo = { id: 'D1', tipo: 'CEDULA', nombre: 'c', estadoValidacion: 'PENDIENTE', tieneArchivo: true } as DocumentoTecnico;
  const docSinArchivo = { id: 'D2', tipo: 'RUT', nombre: 'r', estadoValidacion: 'PENDIENTE', tieneArchivo: false } as DocumentoTecnico;

  it('«Ver archivo» abre el documento propio en otra pestaña y solo aparece en los que tienen archivo', () => {
    const ventana = ventanaFalsa();
    const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
    const { fixture, tecnicosApi } = setup({ documentos: [docConArchivo, docSinArchivo] });

    const botones = fixture.nativeElement.querySelectorAll('[data-ver-archivo]') as NodeListOf<HTMLElement>;
    expect(botones).toHaveLength(1);
    botones[0].click();

    expect(tecnicosApi.getMiArchivoDocumento).toHaveBeenCalledWith('D1');
    expect(ventana.location.href).toBe('https://bucket.test/a.pdf?X-Amz-Expires=300');
    abrir.mockRestore();
  });

  it('si el enlace del documento no llega, cierra la pestaña y avisa', () => {
    const ventana = ventanaFalsa();
    const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
    const { fixture, tecnicosApi, toast } = setup({ documentos: [docConArchivo] });
    tecnicosApi.getMiArchivoDocumento.mockReturnValue(throwError(() => new ApiHttpError('no existe', 404)));

    (fixture.nativeElement.querySelector('[data-ver-archivo]') as HTMLElement).click();

    expect(ventana.close).toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('No se pudo abrir el archivo', 'No pudimos abrir el archivo. Inténtalo de nuevo.');
    abrir.mockRestore();
  });

  it('«Ver comprobante» aparece en toda liquidación con archivo (también en verificación o aprobada) y lo abre', () => {
    const ventana = ventanaFalsa();
    const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
    const { fixture, liquidacionApi } = setup({
      lista: [
        liquidacion({ id: 'a', estado: 'EN_VERIFICACION', tieneArchivo: true }),
        liquidacion({ id: 'b', estado: 'APROBADA', tieneArchivo: true }),
        liquidacion({ id: 'c', estado: 'PENDIENTE_CONSIGNACION', tieneArchivo: false }),
      ],
    });
    const nodo = (id: string) => fixture.nativeElement.querySelector(`[data-testid="ver-comprobante-${id}"]`) as HTMLElement | null;

    expect(nodo('a')).not.toBeNull();
    expect(nodo('b')).not.toBeNull();
    expect(nodo('c')).toBeNull();
    nodo('a')!.click();

    expect(liquidacionApi.getMiArchivoComprobante).toHaveBeenCalledWith('a');
    expect(ventana.location.href).toBe('https://bucket.test/c.jpg?X-Amz-Expires=300');
    abrir.mockRestore();
  });

  it('si el enlace del comprobante no llega, avisa y cierra la pestaña', () => {
    const ventana = ventanaFalsa();
    const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
    const { fixture, liquidacionApi, toast } = setup({ lista: [liquidacion({ id: 'a', estado: 'EN_VERIFICACION', tieneArchivo: true })] });
    liquidacionApi.getMiArchivoComprobante.mockReturnValue(throwError(() => new ApiHttpError('no existe', 404)));

    (fixture.nativeElement.querySelector('[data-testid="ver-comprobante-a"]') as HTMLElement).click();

    expect(ventana.close).toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('No se pudo abrir el archivo', 'No pudimos abrir el archivo. Inténtalo de nuevo.');
    abrir.mockRestore();
  });
});

describe('estado de la revisión del comprobante', () => {
  afterEach(() => TestBed.resetTestingModule());

  const nota = (fixture: ComponentFixture<LiquidacionesTecnicoPage>) =>
    (fixture.nativeElement.querySelector('[data-testid="revision-L-1"]')?.textContent ?? '').trim();

  it('en verificación dice que lo estamos revisando', () => {
    const { fixture } = setup({ lista: [liquidacion({ estado: 'EN_VERIFICACION' })] });

    expect(nota(fixture)).toContain('Estamos revisando tu comprobante');
  });

  it('aprobada y sin otras comisiones pendientes: ya puede trabajar', () => {
    const { fixture } = setup({ lista: [liquidacion({ estado: 'APROBADA' })] });

    expect(nota(fixture)).toBe('Aprobado, ya puedes trabajar.');
  });

  it('con otra comisión pendiente no promete que ya puede trabajar', () => {
    const { fixture } = setup({
      lista: [liquidacion({ estado: 'APROBADA' }), liquidacion({ id: 'L-2' })],
    });

    expect(nota(fixture)).toBe('');
  });
});

describe('Gestión: segmentos, resumen único y recarga compartida', () => {
  afterEach(() => TestBed.resetTestingModule());

  const q = (f: { nativeElement: HTMLElement }, id: string) =>
    f.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

  it('el segmento cambia el contenido: arranca en Comisiones y Documentos lo reemplaza', () => {
    const { fixture } = setup({ lista: [liquidacion()] });
    const segmento = q(fixture, 'gestion-segmento')!;
    expect(segmento.querySelectorAll('ion-segment-button')).toHaveLength(2);
    expect(q(fixture, 'panel-comisiones')!.hasAttribute('hidden')).toBe(false);
    expect(q(fixture, 'panel-documentos')!.hasAttribute('hidden')).toBe(true);

    segmento.dispatchEvent(new CustomEvent('ionChange', { detail: { value: 'documentos' } }));
    fixture.detectChanges();

    expect(q(fixture, 'panel-comisiones')!.hasAttribute('hidden')).toBe(true);
    expect(q(fixture, 'panel-documentos')!.hasAttribute('hidden')).toBe(false);
  });

  it('un solo resumen de la deuda: el monto y una acción para enviar el comprobante', () => {
    const { fixture } = setup({
      lista: [liquidacion({ id: 'a', comision: 15_000 }), liquidacion({ id: 'b', comision: 9_000 })],
    });

    expect(fixture.nativeElement.querySelectorAll('[data-testid="resumen-consignacion"]')).toHaveLength(1);
    expect(q(fixture, 'resumen-monto')!.textContent).toContain('24.000');
    expect(texto(fixture)).not.toContain('Tienes comisión por consignar');
    expect(q(fixture, 'aviso-consignacion')).toBeNull();
    expect(q(fixture, 'enviar-comprobante-resumen')).not.toBeNull();
  });

  it('usa el refresher compartido (cdRecargar) y recargar() vuelve a pedir los datos', () => {
    const { fixture, liquidacionApi } = setup({ lista: [liquidacion()] });
    const refresher = fixture.nativeElement.querySelector('ion-refresher')!;

    expect(refresher.querySelector('cd-recarga-contenido')).not.toBeNull();
    const antes = liquidacionApi.getLiquidacionesPorTecnico.mock.calls.length;
    let terminado = false;
    fixture.componentInstance.recargar().subscribe({ complete: () => (terminado = true) });

    expect(liquidacionApi.getLiquidacionesPorTecnico.mock.calls.length).toBe(antes + 1);
    expect(terminado).toBe(true);
  });

  it('«Declarar documento» lleva la clase cd-cta', () => {
    const { fixture } = setup();

    expect(q(fixture, 'declarar-documento')!.classList.contains('cd-cta')).toBe(true);
  });
});
