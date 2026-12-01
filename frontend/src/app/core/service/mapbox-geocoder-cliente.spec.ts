import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { environment } from '../environment/environment';
import { MapaConfigService } from './mapa-config.service';
import { MapboxGeocoderCliente } from './mapbox-geocoder-cliente';

const FEATURE = {
  geometry: { coordinates: [-72.5, 7.8] },
  properties: { mapbox_id: 'mid', name: 'Calle 1', full_address: 'Calle 1, Cúcuta, Colombia' },
};

describe('MapboxGeocoderCliente', () => {
  let http: HttpTestingController;
  let cliente: MapboxGeocoderCliente;
  const apiKey = signal('pk.backend');

  beforeEach(() => {
    apiKey.set('pk.backend');
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: MapaConfigService, useValue: { apiKey } }],
    });
    http = TestBed.inject(HttpTestingController);
    cliente = TestBed.inject(MapboxGeocoderCliente);
  });

  afterEach(() => {
    http.verify();
    (environment as { mapboxToken: string }).mapboxToken = '';
  });

  it('geocodificar mapea la primera dirección y pone la latitud en su sitio', async () => {
    const resultado = firstValueFrom(cliente.geocodificar('Calle 1'));

    const req = http.expectOne((r) => r.url.endsWith('/search/geocode/v6/forward'));
    expect(req.request.params.get('country')).toBe('co');
    expect(req.request.params.get('limit')).toBe('1');
    expect(req.request.params.get('access_token')).toBe('pk.backend');
    expect(req.request.params.has('permanent')).toBe(false);
    req.flush({ features: [FEATURE] });

    expect(await resultado).toEqual({
      direccionFormateada: 'Calle 1, Cúcuta, Colombia',
      latitud: 7.8,
      longitud: -72.5,
      placeId: 'mid',
    });
  });

  it('geocodificar emite error si no hay resultados', async () => {
    const resultado = firstValueFrom(cliente.geocodificar('Nada'));

    http.expectOne((r) => r.url.endsWith('/forward')).flush({ features: [] });

    await expect(resultado).rejects.toThrow('geocode sin resultados');
  });

  it('inversa pide longitud y latitud', async () => {
    const resultado = firstValueFrom(cliente.inversa(7.8, -72.5));

    const req = http.expectOne((r) => r.url.endsWith('/reverse'));
    expect(req.request.params.get('latitude')).toBe('7.8');
    expect(req.request.params.get('longitude')).toBe('-72.5');
    req.flush({ features: [FEATURE] });

    expect((await resultado).latitud).toBe(7.8);
  });

  it('autocompletar usa el sesgo como proximidad con la longitud primero', async () => {
    const resultado = firstValueFrom(cliente.autocompletar('Calle', { latitud: 7.8, longitud: -72.5 }));

    const req = http.expectOne((r) => r.url.endsWith('/forward'));
    expect(req.request.params.get('autocomplete')).toBe('true');
    expect(req.request.params.get('proximity')).toBe('-72.5,7.8');
    req.flush({ features: [FEATURE, { properties: {} }] });

    expect(await resultado).toEqual([{ descripcion: 'Calle 1, Cúcuta, Colombia', placeId: 'mid' }]);
  });

  it('sin token en ninguna parte emite error sin llamar a Mapbox', async () => {
    apiKey.set('');

    await expect(firstValueFrom(cliente.geocodificar('Calle 1'))).rejects.toThrow('falta el token público');
    http.expectNone(() => true);
  });

  it('usa el token del build si el backend no manda ninguno', () => {
    apiKey.set('');
    (environment as { mapboxToken: string }).mapboxToken = 'pk.build';

    void firstValueFrom(cliente.geocodificar('Calle 1')).catch(() => undefined);

    const req = http.expectOne((r) => r.url.endsWith('/forward'));
    expect(req.request.params.get('access_token')).toBe('pk.build');
    req.flush({ features: [] });
  });
});
