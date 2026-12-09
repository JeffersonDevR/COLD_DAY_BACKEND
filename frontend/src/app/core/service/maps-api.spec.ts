import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom, of } from 'rxjs';
import { MapsApi } from './maps-api';
import { GEOCODIFICADOR_CLIENTE } from '../maps/geocodificador.token';
import { ApiConfig } from './api.config';

describe('MapsApi', () => {
  let api: MapsApi;
  let config: ApiConfig;
  let http: HttpTestingController;
  let geocoder: {
    autocompletar: ReturnType<typeof vi.fn>;
    geocodificar: ReturnType<typeof vi.fn>;
    inversa: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    geocoder = {
      autocompletar: vi.fn(() => of([])),
      geocodificar: vi.fn(() =>
        of({ direccionFormateada: 'Calle Cliente, Cúcuta', latitud: 7.9, longitud: -72.5, placeId: 'cli' }),
      ),
      inversa: vi.fn(() =>
        of({ direccionFormateada: 'Coordenadas Cliente, Cúcuta', latitud: 7.9, longitud: -72.49, placeId: 'cli-inv' }),
      ),
    };
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: GEOCODIFICADOR_CLIENTE, useValue: geocoder },
      ],
    });
    api = TestBed.inject(MapsApi);
    config = TestBed.inject(ApiConfig);
    http = TestBed.inject(HttpTestingController);
    config.setUseMocks(false);
  });

  afterEach(() => http.verify());

  it('estado consulta /api/v1/maps/estado', async () => {
    const promise = firstValueFrom(api.estado());
    const req = http.expectOne('/api/v1/maps/estado');
    expect(req.request.method).toBe('GET');
    req.flush({ enabled: true, configured: true, language: 'es', region: 'CO' });
    expect((await promise).enabled).toBe(true);
  });

  it('geocodificar hace POST con la dirección', async () => {
    const promise = firstValueFrom(api.geocodificar('calle 1'));
    const req = http.expectOne('/api/v1/maps/geocode');
    expect(req.request.body).toEqual({ address: 'calle 1' });
    req.flush({ direccionFormateada: 'calle 1', latitud: 1, longitud: 2, placeId: 'p' });
    expect((await promise).placeId).toBe('p');
    // Backend OK: NO se recurre al cliente.
    expect(geocoder.geocodificar).not.toHaveBeenCalled();
  });

  it('geocodificar cae al cliente cuando el backend falla', async () => {
    const promise = firstValueFrom(api.geocodificar('calle 1'));
    http.expectOne('/api/v1/maps/geocode').flush('sin server key', { status: 503, statusText: 'Unavailable' });
    expect(await promise).toMatchObject({ placeId: 'cli' });
    expect(geocoder.geocodificar).toHaveBeenCalledWith('calle 1');
  });

  it('inversa envía lat y lng como parámetros', async () => {
    const promise = firstValueFrom(api.inversa(4.6, -74.1));
    const req = http.expectOne((r) => r.url === '/api/v1/maps/inversa');
    expect(req.request.params.get('lat')).toBe('4.6');
    expect(req.request.params.get('lng')).toBe('-74.1');
    req.flush({ direccionFormateada: 'x', latitud: 4.6, longitud: -74.1, placeId: 'p' });
    expect((await promise).latitud).toBe(4.6);
    expect(geocoder.inversa).not.toHaveBeenCalled();
  });

  it('inversa cae al cliente cuando el backend falla', async () => {
    const promise = firstValueFrom(api.inversa(7.9, -72.5));
    http.expectOne((r) => r.url === '/api/v1/maps/inversa').flush('boom', { status: 503, statusText: 'Unavailable' });
    expect(await promise).toMatchObject({ placeId: 'cli-inv' });
    expect(geocoder.inversa).toHaveBeenCalledWith(7.9, -72.5);
  });

  it('autocompletar incluye el sesgo cuando viene', async () => {
    const promise = firstValueFrom(api.autocompletar('caobos', { latitud: 7.8, longitud: -72.5 }));
    const req = http.expectOne((r) => r.url === '/api/v1/maps/autocompletar');
    expect(req.request.params.get('input')).toBe('caobos');
    expect(req.request.params.get('lat')).toBe('7.8');
    expect(req.request.params.get('lng')).toBe('-72.5');
    req.flush([{ descripcion: 'Caobos', placeId: 'bk' }]);
    expect(await promise).toEqual([{ descripcion: 'Caobos', placeId: 'bk' }]);
    expect(geocoder.autocompletar).not.toHaveBeenCalled();
  });

  it('autocompletar cae al cliente cuando el backend no trae sugerencias', async () => {
    geocoder.autocompletar.mockReturnValue(of([{ descripcion: 'Calle Cliente', placeId: 'cli-s' }]));
    const promise = firstValueFrom(api.autocompletar('calle x', { latitud: 7.8, longitud: -72.5 }));
    const req = http.expectOne((r) => r.url === '/api/v1/maps/autocompletar');
    req.flush([]); // el backend no encontró nada (equivalente a no tener server key)
    expect(await promise).toEqual([{ descripcion: 'Calle Cliente', placeId: 'cli-s' }]);
    expect(geocoder.autocompletar).toHaveBeenCalledWith('calle x', { latitud: 7.8, longitud: -72.5 });
  });

  it('autocompletar omite el sesgo si no viene', async () => {
    const promise = firstValueFrom(api.autocompletar('centro'));
    const req = http.expectOne((r) => r.url === '/api/v1/maps/autocompletar');
    expect(req.request.params.has('lat')).toBe(false);
    req.flush([]);
    await promise;
  });

  it('en modo mock geocodifica', async () => {
    config.setUseMocks(true);
    const dir = await firstValueFrom(api.geocodificar('Calle 15'));
    expect(dir.direccionFormateada).toBe('Calle 15');
    expect(dir.placeId).toContain('mock-');
  });

  it('en modo mock filtra las sugerencias de autocompletado', async () => {
    config.setUseMocks(true);
    const sugerencias = await firstValueFrom(api.autocompletar('caobos'));
    expect(sugerencias.length).toBe(1);
    expect(sugerencias[0].placeId).toBe('mock-caobos');
    expect(await firstValueFrom(api.autocompletar('zzz'))).toEqual([]);
  });

  it('ruta hace POST con origen y destino y devuelve la geometría', async () => {
    const promise = firstValueFrom(
      api.ruta({ latitud: 7.9, longitud: -72.5 }, { latitud: 7.88, longitud: -72.49 }),
    );
    const req = http.expectOne('/api/v1/maps/ruta');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      origin: { lat: 7.9, lng: -72.5 },
      destination: { lat: 7.88, lng: -72.49 },
    });
    req.flush({ distanciaKm: 2.4, duracionMin: 6, polyline: 'enc_polyline' });
    expect(await promise).toEqual({ distanciaKm: 2.4, duracionMin: 6, polyline: 'enc_polyline' });
  });

  it.each([404, 502, 503])('ruta devuelve null con %i (el mapa no depende de Mapbox)', async (status) => {
    const promise = firstValueFrom(
      api.ruta({ latitud: 7.9, longitud: -72.5 }, { latitud: 7.88, longitud: -72.49 }),
    );
    http.expectOne('/api/v1/maps/ruta').flush('sin ruta', { status, statusText: 'error' });
    expect(await promise).toBeNull();
  });

  it('en modo mock devuelve una ruta sembrada con geometría real', async () => {
    config.setUseMocks(true);
    const ruta = await firstValueFrom(
      api.ruta({ latitud: 7.9, longitud: -72.5 }, { latitud: 7.88, longitud: -72.49 }),
    );
    expect(ruta?.polyline.length).toBeGreaterThan(0);
    expect(ruta?.distanciaKm).toBeGreaterThan(0);
    expect(ruta?.duracionMin).toBeGreaterThan(0);
  });
});
