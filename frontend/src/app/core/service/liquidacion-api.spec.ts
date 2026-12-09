import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { LiquidacionApi } from './liquidacion-api';
import { ApiConfig } from './api.config';
import { MockDbService } from './mock-db.service';
import { LiquidacionApiResponse } from '../models/backend.dto';

function liquidacionDto(overrides: Partial<LiquidacionApiResponse> = {}): LiquidacionApiResponse {
  return {
    id: 'l1',
    otId: 'ot1',
    tecnicoId: 'TEC-001',
    montoCobrado: 100000,
    medioPago: 'EFECTIVO',
    porcentajeComision: 0.15,
    valorComision: 15000,
    estado: 'PENDIENTE_CONSIGNACION',
    comprobanteUrl: null,
    motivoRechazo: null,
    creadaEn: '2026-01-01T00:00:00',
    verificadaEn: null,
    tecnicoNombre: null,
    ...overrides,
  };
}

describe('LiquidacionApi', () => {
  let api: LiquidacionApi;
  let config: ApiConfig;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(LiquidacionApi);
    config = TestBed.inject(ApiConfig);
    http = TestBed.inject(HttpTestingController);
    config.setUseMocks(false);
  });

  afterEach(() => http.verify());

  it('getLiquidacionesPorTecnico traduce la lista', async () => {
    const promise = firstValueFrom(api.getLiquidacionesPorTecnico('TEC-001'));
    http.expectOne('/api/v1/tecnicos/me/liquidaciones').flush([liquidacionDto()]);
    expect((await promise)[0].montoServicio).toBe(100000);
  });

  it('getLiquidacionesPendientesAdmin traduce la lista', async () => {
    const promise = firstValueFrom(api.getLiquidacionesPendientesAdmin());
    http.expectOne('/api/v1/admin/liquidaciones/pendientes').flush([liquidacionDto({ estado: 'EN_VERIFICACION' })]);
    expect((await promise)[0].estado).toBe('EN_VERIFICACION');
  });

  it('getTodasLiquidaciones traduce la lista', async () => {
    const promise = firstValueFrom(api.getTodasLiquidaciones());
    http.expectOne('/api/v1/admin/liquidaciones').flush([liquidacionDto(), liquidacionDto({ id: 'l2' })]);
    expect((await promise).length).toBe(2);
  });

  it('subirComprobante solo envía comprobanteUrl', async () => {
    const promise = firstValueFrom(api.subirComprobante('l1', 'http://img', 'ref-1'));
    const req = http.expectOne('/api/v1/liquidaciones/l1/comprobante');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ receiptUrl: 'http://img' });
    req.flush(null);
    await promise;
  });

  it('aprobarLiquidacion hace POST', async () => {
    const promise = firstValueFrom(api.aprobarLiquidacion('l1'));
    const req = http.expectOne('/api/v1/admin/liquidaciones/l1/aprobar');
    expect(req.request.method).toBe('POST');
    req.flush(null);
    await promise;
  });

  it('rechazarLiquidacion envía el motivo', async () => {
    const promise = firstValueFrom(api.rechazarLiquidacion('l1', 'comprobante ilegible'));
    const req = http.expectOne('/api/v1/admin/liquidaciones/l1/rechazar');
    expect(req.request.body).toEqual({ reason: 'comprobante ilegible' });
    req.flush(null);
    await promise;
  });

  it('revocarLiquidacion envía el motivo', async () => {
    const promise = firstValueFrom(api.revocarLiquidacion('l1', 'no corresponde'));
    const req = http.expectOne('/api/v1/admin/liquidaciones/l1/revocar');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ reason: 'no corresponde' });
    req.flush(null);
    await promise;
  });

  it('registrarPago envía montoCobrado y medioPago', async () => {
    const promise = firstValueFrom(api.registrarPago('ot1', 80000, 'TRANSFERENCIA'));
    const req = http.expectOne('/api/v1/liquidaciones/ot/ot1');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ amountCharged: 80000, paymentMethod: 'TRANSFERENCIA' });
    req.flush(liquidacionDto({ montoCobrado: 80000, medioPago: 'TRANSFERENCIA' }));
    expect((await promise).montoServicio).toBe(80000);
  });

  it('registrarPago en modo mock calcula la comisión', async () => {
    config.setUseMocks(true);
    const liq = await firstValueFrom(api.registrarPago('ot1', 100000, 'EFECTIVO'));
    expect(liq.id).toBe('LIQ-ot1');
    expect(liq.comision).toBe(15000);
    expect(liq.estado).toBe('PENDIENTE_CONSIGNACION');
  });

  it('getArchivoComprobante pide el enlace temporal del comprobante de una liquidación', async () => {
    const promise = firstValueFrom(api.getArchivoComprobante('l1'));
    http.expectOne('/api/v1/admin/liquidaciones/l1/comprobante/archivo')
      .flush({ url: 'https://bucket.test/c.jpg?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' });
    expect((await promise).venceEn).toBe('2026-11-30T10:05:00Z');
  });

  it('getArchivoComprobante falla de forma controlada en modo demo (sin archivos)', async () => {
    config.setUseMocks(true);
    await expect(firstValueFrom(api.getArchivoComprobante('l1'))).rejects.toThrow();
  });

  it('subirArchivoComprobante envía el archivo como multipart y traduce la liquidación', async () => {
    const archivo = new File([new Uint8Array([255, 216, 255])], 'consignacion.jpg', { type: 'image/jpeg' });
    const promise = firstValueFrom(api.subirArchivoComprobante('l1', archivo));
    const req = http.expectOne('/api/v1/liquidaciones/l1/comprobante/archivo');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeInstanceOf(FormData);
    expect((req.request.body as FormData).get('archivo')).toBe(archivo);
    expect(req.request.headers.has('Content-Type')).toBe(false);
    req.flush(liquidacionDto({ tieneArchivo: true }));
    expect(await promise).toMatchObject({ id: 'l1', estado: 'PENDIENTE_CONSIGNACION', tieneArchivo: true });
  });

  it('subirArchivoComprobante en modo demo marca la liquidación con archivo', async () => {
    config.setUseMocks(true);
    const mock = TestBed.inject(MockDbService);
    const id = mock.liquidaciones()[0].id;
    const archivo = new File(['x'], 'consignacion.jpg', { type: 'image/jpeg' });
    expect(await firstValueFrom(api.subirArchivoComprobante(id, archivo))).toMatchObject({ id, tieneArchivo: true });
  });

  it('getMiArchivoComprobante pide el enlace temporal del comprobante de una liquidación propia', async () => {
    const promise = firstValueFrom(api.getMiArchivoComprobante('l1'));
    const req = http.expectOne('/api/v1/liquidaciones/l1/comprobante/archivo');
    expect(req.request.method).toBe('GET');
    req.flush({ url: 'https://bucket.test/c.jpg?X-Amz-Expires=300', venceEn: '2026-11-30T10:05:00Z' });
    expect((await promise).url).toContain('X-Amz-Expires=300');
  });

  it('getMiArchivoComprobante falla de forma controlada en modo demo (sin archivos)', async () => {
    config.setUseMocks(true);
    await expect(firstValueFrom(api.getMiArchivoComprobante('l1'))).rejects.toThrow();
  });
});
