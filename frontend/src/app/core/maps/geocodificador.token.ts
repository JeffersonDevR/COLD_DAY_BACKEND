import { InjectionToken, inject } from '@angular/core';
import { MapboxGeocoderCliente } from '../service/mapbox-geocoder-cliente';
import { GeocodificadorCliente } from './geocodificador';

/**
 * Geocodificador del cliente que usa la app. Hoy es el de Mapbox; para otro
 * proveedor se cambia aquí (o se elige por `MapaConfigService.proveedor`).
 */
export const GEOCODIFICADOR_CLIENTE = new InjectionToken<GeocodificadorCliente>('GEOCODIFICADOR_CLIENTE', {
  providedIn: 'root',
  factory: () => inject(MapboxGeocoderCliente),
});
