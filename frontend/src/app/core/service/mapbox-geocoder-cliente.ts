import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map, throwError } from 'rxjs';
import { environment } from '../environment/environment';
import { GeocodificadorCliente } from '../maps/geocodificador';
import { DireccionApiResponse, SugerenciaApiResponse } from '../models/backend.dto';
import { Point } from '../models/common.models';
import { MapaConfigService } from './mapa-config.service';

const GEOCODING_URL = 'https://api.mapbox.com/search/geocode/v6';

interface FeatureMapbox {
  geometry?: { coordinates?: number[] };
  properties?: { mapbox_id?: string; name?: string; full_address?: string; place_formatted?: string };
}

interface RespuestaMapbox {
  features?: FeatureMapbox[];
}

/**
 * Geocodificación en el navegador con Mapbox Geocoding v6 y el MISMO token
 * público con el que se dibuja el mapa.
 *
 * Es el respaldo de `MapsApi`: cuando el proxy `/api/maps` no responde (token del
 * servidor ausente, backend caído, 401/503), el formulario de direcciones sigue
 * funcionando sin el backend. Devuelve los mismos contratos del proxy.
 *
 * Las búsquedas son temporales (sin `permanent=true`): sirven para mostrar y
 * elegir una dirección, no para almacenar el resultado de Mapbox tal cual.
 */
@Injectable({ providedIn: 'root' })
export class MapboxGeocoderCliente extends GeocodificadorCliente {
  private readonly http = inject(HttpClient);
  private readonly config = inject(MapaConfigService);

  autocompletar(input: string, sesgo?: Point): Observable<SugerenciaApiResponse[]> {
    const parametros: Record<string, string> = {
      q: input,
      autocomplete: 'true',
      country: 'co',
      language: 'es',
      limit: '5',
    };
    if (sesgo) parametros['proximity'] = `${sesgo.longitud},${sesgo.latitud}`;
    return this.consultar('forward', parametros).pipe(
      map((respuesta) =>
        (respuesta.features ?? [])
          .map((f) => ({ descripcion: textoDe(f), placeId: f.properties?.mapbox_id ?? '' }))
          .filter((s) => s.descripcion !== ''),
      ),
    );
  }

  geocodificar(direccion: string): Observable<DireccionApiResponse> {
    return this.consultar('forward', { q: direccion, country: 'co', language: 'es', limit: '1' }).pipe(
      map(primera),
    );
  }

  inversa(lat: number, lng: number): Observable<DireccionApiResponse> {
    return this.consultar('reverse', {
      latitude: String(lat),
      longitude: String(lng),
      language: 'es',
      limit: '1',
    }).pipe(map(primera));
  }

  private consultar(operacion: 'forward' | 'reverse', parametros: Record<string, string>): Observable<RespuestaMapbox> {
    const token = (this.config.apiKey() || environment.mapboxToken || '').trim();
    if (!token) return throwError(() => new Error('Mapbox no disponible: falta el token público'));
    return this.http.get<RespuestaMapbox>(`${GEOCODING_URL}/${operacion}`, {
      params: { ...parametros, access_token: token },
    });
  }
}

function textoDe(feature: FeatureMapbox): string {
  const p = feature.properties;
  if (p?.full_address) return p.full_address;
  const nombre = p?.name ?? '';
  return p?.place_formatted ? `${nombre}, ${p.place_formatted}` : nombre;
}

function primera(respuesta: RespuestaMapbox): DireccionApiResponse {
  const feature = respuesta.features?.[0];
  const [lng, lat] = feature?.geometry?.coordinates ?? [];
  if (!feature || lng === undefined || lat === undefined || textoDe(feature) === '') {
    throw new Error('geocode sin resultados');
  }
  return {
    direccionFormateada: textoDe(feature),
    latitud: lat,
    longitud: lng,
    placeId: feature.properties?.mapbox_id ?? '',
  };
}
