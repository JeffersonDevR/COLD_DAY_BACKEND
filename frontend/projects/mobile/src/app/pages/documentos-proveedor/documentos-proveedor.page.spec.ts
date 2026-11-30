import { ApiHttpError } from '@core/alertas/api-http.error';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { provideIonicAngular } from '@ionic/angular';
import { Observable, of, Subject, throwError } from 'rxjs';
import { signal } from '@angular/core';
import { DocumentoProveedorResponse } from '@core/models/common.models';
import { ProveedorRegistroService } from '@core/service/proveedor-registro.service';
import { ProveedoresApi } from '@core/service/proveedores-api';
import { MobileToastService } from '../../core/toast.service';
import { DocumentosProveedorPage } from './documentos-proveedor.page';

function setup({
  documentos = [] as DocumentoProveedorResponse[],
  estado = 'PENDIENTE' as 'PENDIENTE' | 'APROBADO' | 'RECHAZADO',
  razonSocial = 'Suministros del Norte',
  nit = '900123456-1',
} = {}) {
  const perfil = { id: 'PROV-1', razonSocial, nit, activo: true, estadoValidacion: estado };
  const api = {
    getMiPerfil: vi.fn(() => of(perfil)),
    completarMiPerfil: vi.fn((r: string, n: string) => of({ ...perfil, razonSocial: r, nit: n })),
    getMisDocumentos: vi.fn(() => of(documentos)),
    registrarDocumento: vi.fn(() => of({ id: 1, tipo: 'RUT' })),
    getMiArchivoDocumento: vi.fn(
      (_id: number | string) => of({ url: 'https://bucket.test/a.pdf?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' }),
    ),
    subirArchivoDocumento: vi.fn(
      (_id: number, _archivo: File): Observable<DocumentoProveedorResponse> => of({ id: 1, tipo: 'RUT', tieneArchivo: true }),
    ),
  };
  const registro = { estadoValidacion: signal(estado) };
  const toast = { success: vi.fn(), info: vi.fn(), warning: vi.fn(), error: vi.fn() };

  TestBed.configureTestingModule({
    imports: [DocumentosProveedorPage],
    providers: [
      provideIonicAngular(),
      provideHttpClient(),
      provideRouter([]),
      { provide: ProveedoresApi, useValue: api },
      { provide: ProveedorRegistroService, useValue: registro },
      { provide: MobileToastService, useValue: toast },
    ],
  });

  const fixture: ComponentFixture<DocumentosProveedorPage> =
    TestBed.createComponent(DocumentosProveedorPage);
  fixture.detectChanges();
  return { fixture, api, toast };
}

function texto(fixture: ComponentFixture<DocumentosProveedorPage>): string {
  return (fixture.nativeElement.textContent as string) ?? '';
}

describe('DocumentosProveedorPage (C2)', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('no pide los datos de la empresa si ya están completos', () => {
    const { fixture } = setup();
    expect(fixture.nativeElement.querySelector('[data-testid="datos-empresa"]')).toBeNull();
  });

  it('pide razón social y NIT mientras faltan y los guarda', () => {
    const { fixture, api, toast } = setup({ razonSocial: '', nit: '' });
    expect(fixture.nativeElement.querySelector('[data-testid="datos-empresa"]')).toBeTruthy();

    fixture.componentInstance.datosForm.setValue({ razonSocial: ' Frío SAS ', nit: '900-1' });
    fixture.componentInstance.guardarDatos();
    fixture.detectChanges();

    expect(api.completarMiPerfil).toHaveBeenCalledWith('Frío SAS', '900-1');
    expect(toast.success).toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="datos-empresa"]')).toBeNull();
  });

  it('no guarda los datos de la empresa con el formulario vacío', () => {
    const { fixture, api } = setup({ razonSocial: '', nit: '' });
    fixture.componentInstance.guardarDatos();
    expect(api.completarMiPerfil).not.toHaveBeenCalled();
  });

  it('explica el estado de validación de la sesión', () => {
    const { fixture } = setup({ estado: 'APROBADO' });
    expect(texto(fixture)).toContain('aprobada');
  });

  it('muestra el estado vacío de documentos', () => {
    const { fixture } = setup();
    expect(fixture.nativeElement.querySelector('[data-testid="documentos-vacio"]')).toBeTruthy();
  });

  it('declara un documento con tipo y vencimiento', () => {
    const { fixture, api, toast } = setup();
    fixture.componentInstance.registrar({ tipo: 'RUT', fechaVencimiento: '2027-12-31' });
    expect(api.registrarDocumento).toHaveBeenCalledWith('RUT', '2027-12-31');
    expect(toast.success).toHaveBeenCalled();
  });

  it('el vencimiento es opcional: el RUT o la certificación bancaria pueden no vencer', () => {
    const { fixture, api } = setup();
    fixture.componentInstance.registrar({ tipo: 'CERTIFICACION_BANCARIA' });
    expect(api.registrarDocumento).toHaveBeenCalledWith('CERTIFICACION_BANCARIA', undefined);
  });

  it('si falla al declarar avisa con el error y no recarga la lista', () => {
    const { fixture, api, toast } = setup();
    api.registrarDocumento.mockReturnValueOnce(throwError(() => new Error('sin red')));

    fixture.componentInstance.registrar({ tipo: 'RUT' });

    expect(toast.error).toHaveBeenCalled();
    expect(api.getMisDocumentos).toHaveBeenCalledTimes(1);
  });

  it('ofrece los tipos de documento de una empresa', () => {
    const { fixture } = setup();
    const tipos = fixture.componentInstance.tiposDocumento;

    expect(tipos.map((t) => t.valor)).toEqual([
      'RUT',
      'CAMARA_COMERCIO',
      'CEDULA_REPRESENTANTE',
      'CERTIFICACION_BANCARIA',
      'OTRO',
    ]);
    expect(tipos.map((t) => t.etiqueta)).toContain('Cámara de Comercio');
    expect(tipos.map((t) => t.etiqueta)).toContain('Cédula del representante legal');
  });

  it('lista los documentos declarados', () => {
    const { fixture } = setup({
      documentos: [{ id: 1, tipo: 'RUT', fechaVencimiento: '2099-12-31' }],
    });
    expect(texto(fixture)).toContain('RUT');
    expect(texto(fixture)).toContain('2099');
  });

  it('marca la vigencia de cada documento igual que en la pantalla del técnico', () => {
    const { fixture } = setup({
      documentos: [
        { id: 1, tipo: 'RUT', fechaVencimiento: '2020-01-01' },
        { id: 2, tipo: 'CAMARA_COMERCIO', fechaVencimiento: '2099-01-01' },
        { id: 3, tipo: 'OTRO' },
      ],
    });
    const q = (id: string) =>
      (fixture.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null)?.textContent ?? '';

    expect(q('vigencia-1')).toContain('Vencido');
    expect(q('vigencia-2')).toContain('Vigente');
    expect(fixture.nativeElement.querySelector('[data-testid="vigencia-3"]')).toBeNull();
    expect(q('documento-2')).toContain('Cámara de Comercio');
  });

  it('avisa arriba cuando hay documentos vencidos', () => {
    const { fixture } = setup({
      documentos: [{ id: 1, tipo: 'RUT', fechaVencimiento: '2020-01-01' }],
    });
    const aviso = fixture.nativeElement.querySelector('[data-testid="aviso-documentos"]') as HTMLElement | null;

    expect(aviso).not.toBeNull();
    expect(aviso!.textContent).toContain('1 vencido');
  });

  it('con los documentos al día no hay aviso', () => {
    const { fixture } = setup({
      documentos: [{ id: 1, tipo: 'RUT', fechaVencimiento: '2099-12-31' }],
    });

    expect(fixture.nativeElement.querySelector('[data-testid="aviso-documentos"]')).toBeNull();
  });

  it('el héroe cuenta los documentos declarados', () => {
    const { fixture } = setup({
      documentos: [
        { id: 1, tipo: 'RUT', fechaVencimiento: '2027-12-31' },
        { id: 2, tipo: 'CEDULA' },
      ],
    });
    expect(
      fixture.nativeElement.querySelector('[data-testid="documentos-conteo"]')?.textContent?.trim(),
    ).toContain('2 documentos declarados');
  });

  it('usa la etiqueta canónica del tipo de documento', () => {
    const { fixture } = setup({
      documentos: [{ id: 3, tipo: 'CERTIFICADO', fechaVencimiento: '2027-10-01' }],
    });
    expect(texto(fixture)).toContain('Certificado');

    const page = fixture.componentInstance;
    expect(page.etiquetaDocumento('OTRO')).toBe('Otro');
  });
});

describe('Documentos: deslizar para recargar', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('tiene el indicador en la pantalla', () => {
    const { fixture } = setup();
    expect(fixture.nativeElement.querySelector('ion-refresher[slot="fixed"]')).not.toBeNull();
  });

  it('trae los datos nuevos', () => {
    const contexto = setup();
    const { fixture } = contexto;
    contexto.api.getMisDocumentos.mockReturnValue(of([{ id: 9, tipo: 'RUT' } as never]));
    fixture.componentInstance.recargar().subscribe();
    fixture.detectChanges();
    expect(fixture.componentInstance.documentos()).toHaveLength(1);
  });

  it('si falla, entrega el error y conserva lo que se ve', () => {
    const contexto = setup();
    const { fixture } = contexto;
    contexto.api.getMisDocumentos.mockReturnValue(throwError(() => new ApiHttpError('boom', 500)));
    const error = vi.fn();
    fixture.componentInstance.recargar().subscribe({ error });
    fixture.detectChanges();
    expect(error).toHaveBeenCalled();
    expect(fixture.componentInstance.documentos()).toHaveLength(0);
  });

  describe('archivos adjuntos', () => {
    const pdf = () => new File(['x'], 'rut.pdf', { type: 'application/pdf' });

    it('declara con archivo: crea el documento y le sube el archivo', () => {
      const { fixture, api, toast } = setup();
      const archivo = pdf();

      fixture.componentInstance.registrar({ tipo: 'RUT', archivo });

      expect(api.registrarDocumento).toHaveBeenCalledTimes(1);
      expect(api.subirArchivoDocumento).toHaveBeenCalledWith(1, archivo);
      expect(toast.success).toHaveBeenCalledTimes(1);
      expect(toast.error).not.toHaveBeenCalled();
    });

    it('declara sin archivo: no intenta subir nada (flujo de siempre)', () => {
      const { fixture, api } = setup();

      fixture.componentInstance.registrar({ tipo: 'RUT' });

      expect(api.subirArchivoDocumento).not.toHaveBeenCalled();
    });

    it('si la subida falla el documento queda declarado sin archivo y se avisa (sin duplicarlo)', () => {
      const { fixture, api, toast } = setup();
      api.subirArchivoDocumento.mockReturnValue(throwError(() => new ApiHttpError('sin bucket', 503)));

      fixture.componentInstance.registrar({ tipo: 'RUT', archivo: pdf() });

      expect(api.registrarDocumento).toHaveBeenCalledTimes(1);
      expect(toast.error).toHaveBeenCalledWith('Documento declarado, pero no se subió el archivo', expect.any(String));
      expect(api.getMisDocumentos.mock.calls.length).toBeGreaterThan(1); // se recargó la lista
      expect(fixture.componentInstance.guardando()).toBe(false);
      expect(fixture.componentInstance.mostrarForm()).toBe(false);
    });

    it('«Adjuntar archivo» sube al documento elegido, recarga y avisa', () => {
      const { fixture, api, toast } = setup({ documentos: [{ id: 5, tipo: 'RUT', tieneArchivo: false }] });
      const archivo = pdf();
      const antes = api.getMisDocumentos.mock.calls.length;

      fixture.componentInstance.adjuntarArchivo({ id: '5', archivo });

      expect(api.subirArchivoDocumento).toHaveBeenCalledWith(5, archivo);
      expect(api.getMisDocumentos.mock.calls.length).toBeGreaterThan(antes);
      expect(toast.success).toHaveBeenCalledWith('Archivo adjuntado', expect.any(String));
      expect(fixture.componentInstance.adjuntando()).toBeNull();
    });

    it('un segundo toque mientras sube no repite la petición', () => {
      const { fixture, api } = setup({ documentos: [{ id: 5, tipo: 'RUT', tieneArchivo: false }] });
      const pendiente = new Subject<DocumentoProveedorResponse>();
      api.subirArchivoDocumento.mockReturnValue(pendiente);

      fixture.componentInstance.adjuntarArchivo({ id: '5', archivo: pdf() });
      fixture.componentInstance.adjuntarArchivo({ id: '5', archivo: pdf() });

      expect(api.subirArchivoDocumento).toHaveBeenCalledTimes(1);
      expect(fixture.componentInstance.adjuntando()).toBe('5');
    });

    it('si adjuntar falla, avisa con el mensaje y libera el botón', () => {
      const { fixture, api, toast } = setup({ documentos: [{ id: 5, tipo: 'RUT', tieneArchivo: true }] });
      api.subirArchivoDocumento.mockReturnValue(throwError(() => new ApiHttpError('ya aprobada', 409)));

      fixture.componentInstance.adjuntarArchivo({ id: '5', archivo: pdf() });

      expect(toast.error).toHaveBeenCalledWith('No se pudo adjuntar el archivo', expect.any(String));
      expect(fixture.componentInstance.adjuntando()).toBeNull();
    });

    it('la lista dice qué documentos tienen archivo y se puede reemplazar solo con la cuenta sin aprobar', () => {
      const docs = [{ id: 5, tipo: 'RUT', tieneArchivo: true }, { id: 6, tipo: 'OTRO', tieneArchivo: false }];
      const pendiente = setup({ documentos: docs });
      expect(texto(pendiente.fixture)).toContain('Archivo cargado');
      expect(texto(pendiente.fixture)).toContain('Sin archivo');
      expect(texto(pendiente.fixture)).toContain('Reemplazar archivo');
      TestBed.resetTestingModule();

      const aprobado = setup({ documentos: docs, estado: 'APROBADO' });
      expect(texto(aprobado.fixture)).not.toContain('Reemplazar archivo');
      expect(texto(aprobado.fixture)).toContain('Adjuntar archivo');
    });

    it('ya no dice que el archivo no se sube', () => {
      const { fixture } = setup();
      fixture.componentInstance.mostrarForm.set(true);
      fixture.detectChanges();

      expect(texto(fixture)).not.toContain('Todavía no se sube el archivo');
    });
  });

  describe('abrir el propio archivo', () => {
    const ventanaFalsa = () => ({ location: { href: 'about:blank' }, opener: {} as unknown, close: vi.fn() });
    const botonVer = (f: ComponentFixture<DocumentosProveedorPage>) =>
      f.nativeElement.querySelector('[data-ver-archivo]') as HTMLElement | null;

    it('«Ver archivo» pide el enlace del documento y lo abre en otra pestaña', () => {
      const ventana = ventanaFalsa();
      const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
      const { fixture, api } = setup({ documentos: [{ id: 5, tipo: 'RUT', tieneArchivo: true }] });

      botonVer(fixture)!.click();

      expect(api.getMiArchivoDocumento).toHaveBeenCalledWith('5');
      expect(abrir).toHaveBeenCalledTimes(1);
      expect(ventana.location.href).toBe('https://bucket.test/a.pdf?X-Amz-Expires=300');
      abrir.mockRestore();
    });

    it('un documento sin archivo no ofrece «Ver archivo»', () => {
      const { fixture } = setup({ documentos: [{ id: 5, tipo: 'RUT', tieneArchivo: false }] });

      expect(botonVer(fixture)).toBeNull();
    });

    it('si el enlace no llega, cierra la pestaña en blanco y avisa', () => {
      const ventana = ventanaFalsa();
      const abrir = vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
      const { fixture, api, toast } = setup({ documentos: [{ id: 5, tipo: 'RUT', tieneArchivo: true }] });
      api.getMiArchivoDocumento.mockReturnValue(throwError(() => new ApiHttpError('no existe', 404)));

      botonVer(fixture)!.click();

      expect(ventana.close).toHaveBeenCalled();
      expect(toast.error).toHaveBeenCalledWith('No se pudo abrir el archivo', 'No pudimos abrir el archivo. Inténtalo de nuevo.');
      abrir.mockRestore();
    });
  });
});
