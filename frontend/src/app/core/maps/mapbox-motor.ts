import { Injectable, inject, signal } from '@angular/core';
import type { GeoJSONSource, Map as MapaMapbox, Marker } from 'mapbox-gl';
import { environment } from '../environment/environment';
import { MapaConfigService } from '../service/mapa-config.service';
import {
  Coordenada,
  EscenaMapa,
  EstiloMarcador,
  MapaInstancia,
  MapaMotor,
  MapaOpciones,
} from './mapa-motor';

type ModuloMapbox = typeof import('mapbox-gl').default;

/** Estilo oscuro de Mapbox: combina con la plataforma (tema oscuro único). */
export const ESTILO_MAPA = 'mapbox://styles/mapbox/dark-v11';

/**
 * Mapbox usa teselas de 512 px: el mismo encuadre pide un nivel menos que el
 * mapa de 256 px con el que se definió la configuración del backend.
 */
const DESFASE_ZOOM = 1;

/** Colores del marcador por estilo (paleta Stitch: cian técnico, ámbar destino). */
const COLOR_POR_ESTILO: Record<EstiloMarcador, { fill: string; stroke: string; zIndex: string }> = {
  tecnico: { fill: '#22d3ee', stroke: '#04121a', zIndex: '2' },
  destino: { fill: '#f59e0b', stroke: '#1a1204', zIndex: '1' },
};

const COLOR_LINEA = '#22d3ee';

/**
 * Motor de mapa de Mapbox GL JS. Es el único archivo que conoce `mapbox-gl`: el
 * resto de la app habla con `MapaMotor`. El SDK se descarga la primera vez que se
 * pide el mapa (carga perezosa) y usa el token público que publica el backend en
 * `GET /api/config/maps` o, si falta, el que inyecta el build.
 */
@Injectable({ providedIn: 'root' })
export class MapboxMotor extends MapaMotor {
  private readonly config = inject(MapaConfigService);

  readonly nombre = 'mapbox';

  private readonly estaListo = signal(false);
  private readonly estaCargando = signal(false);
  readonly listo = this.estaListo.asReadonly();
  readonly cargando = this.estaCargando.asReadonly();
  /** Motivo legible del último fallo de carga; `null` si no lo hubo. */
  readonly errorCarga = signal<string | null>(null);

  private modulo: ModuloMapbox | null = null;
  private carga: Promise<boolean> | null = null;

  cargar(): Promise<boolean> {
    this.carga ??= this.iniciar();
    return this.carga;
  }

  reintentar(): Promise<boolean> {
    if (this.estaListo()) return Promise.resolve(true);
    this.carga = null;
    return this.cargar();
  }

  crear(el: HTMLElement, opciones: MapaOpciones): MapaInstancia {
    if (!this.modulo) throw new Error('Mapbox aún no está cargado');
    return new InstanciaMapbox(this.modulo, el, opciones);
  }

  private async iniciar(): Promise<boolean> {
    const token = (this.config.apiKey() || environment.mapboxToken || '').trim();
    if (!token) {
      this.errorCarga.set('Falta el token público de Mapbox.');
      return false;
    }
    this.estaCargando.set(true);
    this.errorCarga.set(null);
    try {
      const modulo = (await import('mapbox-gl')).default;
      modulo.accessToken = token;
      this.modulo = modulo;
      this.estaListo.set(true);
      return true;
    } catch {
      this.errorCarga.set('No fue posible cargar Mapbox.');
      return false;
    } finally {
      this.estaCargando.set(false);
    }
  }
}

class InstanciaMapbox implements MapaInstancia {
  private mapa: MapaMapbox | null;
  private readonly marcadores = new Map<string, Marker>();
  private readonly lineas = new Set<string>();
  private escena: EscenaMapa = { marcadores: [], lineas: [] };

  constructor(
    private readonly mapbox: ModuloMapbox,
    el: HTMLElement,
    opciones: MapaOpciones,
  ) {
    this.mapa = new mapbox.Map({
      container: el,
      style: ESTILO_MAPA,
      center: [opciones.centro.lng, opciones.centro.lat],
      zoom: opciones.zoom - DESFASE_ZOOM,
      minZoom: opciones.zoomMin - DESFASE_ZOOM,
      maxZoom: opciones.zoomMax - DESFASE_ZOOM,
      maxBounds: [
        [opciones.limites.west, opciones.limites.south],
        [opciones.limites.east, opciones.limites.north],
      ],
      attributionControl: true,
    });
    this.mapa.addControl(new mapbox.NavigationControl({ showCompass: false }), 'top-right');
  }

  actualizar(escena: EscenaMapa): void {
    this.escena = escena;
    this.dibujarMarcadores();
    this.cuandoElEstiloEsteListo(() => this.dibujarLineas());
  }

  ajustarA(puntos: Coordenada[], margenPx: number): void {
    if (!this.mapa || puntos.length === 0) return;
    const limites = new this.mapbox.LngLatBounds();
    for (const punto of puntos) limites.extend([punto.lng, punto.lat]);
    this.mapa.fitBounds(limites, { padding: margenPx, animate: false });
  }

  centrarEn(centro: Coordenada): void {
    this.mapa?.setCenter([centro.lng, centro.lat]);
  }

  alMoverCentro(accion: (centro: Coordenada) => void): void {
    const mapa = this.mapa;
    if (!mapa) return;
    mapa.on('moveend', () => {
      const centro = mapa.getCenter();
      accion({ lat: centro.lat, lng: centro.lng });
    });
  }

  destruir(): void {
    for (const marcador of this.marcadores.values()) marcador.remove();
    this.marcadores.clear();
    this.lineas.clear();
    this.mapa?.remove();
    this.mapa = null;
  }

  private dibujarMarcadores(): void {
    if (!this.mapa) return;
    const ids = new Set(this.escena.marcadores.map((m) => m.id));
    for (const [id, marcador] of this.marcadores) {
      if (!ids.has(id)) {
        marcador.remove();
        this.marcadores.delete(id);
      }
    }
    for (const spec of this.escena.marcadores) {
      const posicion: [number, number] = [spec.posicion.lng, spec.posicion.lat];
      const actual = this.marcadores.get(spec.id);
      if (actual) {
        actual.setLngLat(posicion);
        actual.getElement().title = spec.titulo;
        continue;
      }
      const marcador = new this.mapbox.Marker({ element: elementoMarcador(spec.estilo, spec.titulo) })
        .setLngLat(posicion)
        .addTo(this.mapa);
      this.marcadores.set(spec.id, marcador);
    }
  }

  private dibujarLineas(): void {
    const mapa = this.mapa;
    if (!mapa) return;
    const validas = this.escena.lineas.filter((l) => l.puntos.length >= 2);
    const ids = new Set(validas.map((l) => l.id));

    for (const id of [...this.lineas]) {
      if (ids.has(id)) continue;
      if (mapa.getLayer(idCapa(id))) mapa.removeLayer(idCapa(id));
      if (mapa.getSource(idFuente(id))) mapa.removeSource(idFuente(id));
      this.lineas.delete(id);
    }
    for (const spec of validas) {
      const datos = {
        type: 'Feature' as const,
        properties: {},
        geometry: { type: 'LineString' as const, coordinates: spec.puntos.map((p) => [p.lng, p.lat]) },
      };
      const fuente = mapa.getSource(idFuente(spec.id)) as GeoJSONSource | undefined;
      if (fuente) {
        fuente.setData(datos);
        continue;
      }
      mapa.addSource(idFuente(spec.id), { type: 'geojson', data: datos });
      mapa.addLayer({
        id: idCapa(spec.id),
        type: 'line',
        source: idFuente(spec.id),
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: { 'line-color': COLOR_LINEA, 'line-opacity': 0.9, 'line-width': 3 },
      });
      this.lineas.add(spec.id);
    }
  }

  /** Las capas solo se pueden añadir con el estilo cargado: se espera a `load` la primera vez. */
  private cuandoElEstiloEsteListo(accion: () => void): void {
    if (!this.mapa) return;
    if (this.mapa.isStyleLoaded()) {
      accion();
    } else {
      this.mapa.once('load', accion);
    }
  }
}

const idFuente = (id: string) => `linea-${id}`;
const idCapa = (id: string) => `capa-linea-${id}`;

function elementoMarcador(estilo: EstiloMarcador, titulo: string): HTMLElement {
  const color = COLOR_POR_ESTILO[estilo];
  const el = document.createElement('div');
  el.title = titulo;
  el.setAttribute('role', 'img');
  el.setAttribute('aria-label', titulo);
  el.style.cssText =
    `width:16px;height:16px;border-radius:50%;background:${color.fill};` +
    `border:2px solid ${color.stroke};z-index:${color.zIndex};`;
  return el;
}
