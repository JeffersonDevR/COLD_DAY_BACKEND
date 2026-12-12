import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { environment } from '../environment/environment';
import { MapaConfigService } from '../service/mapa-config.service';
import { ESTILO_MAPA, MapboxMotor } from './mapbox-motor';
import { MapaOpciones } from './mapa-motor';

const mapas: FakeMapa[] = [];
const marcadores: FakeMarcador[] = [];

class FakeMarcador {
  elemento: HTMLElement;
  posicion: [number, number] = [0, 0];
  quitado = false;
  constructor(opciones: { element: HTMLElement }) {
    this.elemento = opciones.element;
    marcadores.push(this);
  }
  setLngLat(p: [number, number]) {
    this.posicion = p;
    return this;
  }
  addTo() {
    return this;
  }
  getElement() {
    return this.elemento;
  }
  remove() {
    this.quitado = true;
  }
}

class FakeMapa {
  fuentes = new Map<string, unknown>();
  capas = new Set<string>();
  estiloCargado = true;
  alCargar: (() => void) | null = null;
  removido = false;
  ajustes: unknown[] = [];
  centro: unknown = null;
  constructor(public opciones: Record<string, unknown>) {
    mapas.push(this);
  }
  addControl() {
    return this;
  }
  isStyleLoaded() {
    return this.estiloCargado;
  }
  once(_evento: string, accion: () => void) {
    this.alCargar = accion;
  }
  getSource(id: string) {
    return this.fuentes.get(id);
  }
  getLayer(id: string) {
    return this.capas.has(id) ? {} : undefined;
  }
  addSource(id: string, fuente: { data: unknown }) {
    this.fuentes.set(id, { setData: vi.fn(), data: fuente.data });
  }
  addLayer(capa: { id: string }) {
    this.capas.add(capa.id);
  }
  removeLayer(id: string) {
    this.capas.delete(id);
  }
  removeSource(id: string) {
    this.fuentes.delete(id);
  }
  fitBounds(...argumentos: unknown[]) {
    this.ajustes.push(argumentos);
  }
  setCenter(c: unknown) {
    this.centro = c;
  }
  oyentes = new Map<string, () => void>();
  on(evento: string, accion: () => void) {
    this.oyentes.set(evento, accion);
  }
  getCenter() {
    return { lng: -72.5, lat: 7.89 };
  }
  remove() {
    this.removido = true;
  }
}

class FakeLimites {
  puntos: [number, number][] = [];
  extend(p: [number, number]) {
    this.puntos.push(p);
  }
}

const mapboxFalso = {
  accessToken: '',
  Map: FakeMapa,
  Marker: FakeMarcador,
  NavigationControl: class {},
  LngLatBounds: FakeLimites,
};

vi.mock('mapbox-gl', () => ({ default: mapboxFalso }));

const OPCIONES: MapaOpciones = {
  centro: { lat: 7.89, lng: -72.5 },
  zoom: 13,
  zoomMin: 11,
  zoomMax: 18,
  limites: { north: 8.08, south: 7.76, east: -72.41, west: -72.6 },
};

describe('MapboxMotor', () => {
  let apiKey: ReturnType<typeof signal<string>>;
  let motor: MapboxMotor;

  beforeEach(() => {
    mapas.length = 0;
    marcadores.length = 0;
    mapboxFalso.accessToken = '';
    apiKey = signal('pk.backend');
    TestBed.configureTestingModule({ providers: [{ provide: MapaConfigService, useValue: { apiKey } }] });
    motor = TestBed.inject(MapboxMotor);
  });

  afterEach(() => {
    (environment as { mapboxToken: string }).mapboxToken = '';
  });

  it('se llama mapbox y arranca sin cargar', () => {
    expect(motor.nombre).toBe('mapbox');
    expect(motor.listo()).toBe(false);
    expect(motor.cargando()).toBe(false);
  });

  it('carga el SDK con el token que publica el backend', async () => {
    expect(await motor.cargar()).toBe(true);

    expect(motor.listo()).toBe(true);
    expect(mapboxFalso.accessToken).toBe('pk.backend');
  });

  it('sin token en ninguna parte no carga y lo explica', async () => {
    apiKey.set('');

    expect(await motor.cargar()).toBe(false);

    expect(motor.listo()).toBe(false);
    expect(motor.errorCarga()).toBe('Falta el token público de Mapbox.');
  });

  it('usa el token del build si el backend no manda ninguno', async () => {
    apiKey.set('');
    (environment as { mapboxToken: string }).mapboxToken = 'pk.build';

    expect(await motor.cargar()).toBe(true);
    expect(mapboxFalso.accessToken).toBe('pk.build');
  });

  it('crear antes de cargar falla con un mensaje claro', () => {
    expect(() => motor.crear(document.createElement('div'), OPCIONES)).toThrow('Mapbox aún no está cargado');
  });

  describe('instancia', () => {
    const crear = async () => {
      await motor.cargar();
      const el = document.createElement('div');
      const instancia = motor.crear(el, OPCIONES);
      return { instancia, mapa: mapas[0] };
    };

    it('crea el mapa oscuro con longitud primero, un nivel de zoom menos y límites', async () => {
      const { mapa } = await crear();

      expect(mapa.opciones['style']).toBe(ESTILO_MAPA);
      expect(mapa.opciones['center']).toEqual([-72.5, 7.89]);
      expect(mapa.opciones['zoom']).toBe(12);
      expect(mapa.opciones['minZoom']).toBe(10);
      expect(mapa.opciones['maxZoom']).toBe(17);
      expect(mapa.opciones['maxBounds']).toEqual([
        [-72.6, 7.76],
        [-72.41, 8.08],
      ]);
    });

    it('sincroniza marcadores: crea, mueve y quita', async () => {
      const { instancia } = await crear();
      const tecnico = { id: 't', posicion: { lat: 7.9, lng: -72.51 }, titulo: 'Técnico', estilo: 'tecnico' as const };

      instancia.actualizar({ marcadores: [tecnico], lineas: [] });
      expect(marcadores).toHaveLength(1);
      expect(marcadores[0].posicion).toEqual([-72.51, 7.9]);
      expect(marcadores[0].elemento.getAttribute('aria-label')).toBe('Técnico');

      instancia.actualizar({ marcadores: [{ ...tecnico, posicion: { lat: 7.91, lng: -72.52 } }], lineas: [] });
      expect(marcadores).toHaveLength(1);
      expect(marcadores[0].posicion).toEqual([-72.52, 7.91]);

      instancia.actualizar({ marcadores: [], lineas: [] });
      expect(marcadores[0].quitado).toBe(true);
    });

    it('dibuja la línea con longitud primero y descarta las de menos de dos puntos', async () => {
      const { instancia, mapa } = await crear();
      const puntos = [
        { lat: 7.9, lng: -72.5 },
        { lat: 7.91, lng: -72.49 },
      ];

      instancia.actualizar({
        marcadores: [],
        lineas: [
          { id: 'ruta', puntos },
          { id: 'corta', puntos: [puntos[0]] },
        ],
      });

      expect([...mapa.capas]).toEqual(['capa-linea-ruta']);
      expect((mapa.fuentes.get('linea-ruta') as { data: { geometry: { coordinates: number[][] } } }).data.geometry.coordinates)
        .toEqual([
          [-72.5, 7.9],
          [-72.49, 7.91],
        ]);

      instancia.actualizar({ marcadores: [], lineas: [] });
      expect(mapa.capas.size).toBe(0);
      expect(mapa.fuentes.size).toBe(0);
    });

    it('espera a que el estilo cargue antes de añadir capas', async () => {
      const { instancia, mapa } = await crear();
      mapa.estiloCargado = false;

      instancia.actualizar({
        marcadores: [],
        lineas: [{ id: 'ruta', puntos: [{ lat: 1, lng: 1 }, { lat: 2, lng: 2 }] }],
      });
      expect(mapa.capas.size).toBe(0);

      mapa.alCargar?.();
      expect(mapa.capas.size).toBe(1);
    });

    it('avisa el centro (lat/lng) cuando el usuario termina de mover el mapa', async () => {
      const { instancia, mapa } = await crear();
      const alMover = vi.fn();

      instancia.alMoverCentro?.(alMover);
      mapa.oyentes.get('moveend')?.();

      expect(alMover).toHaveBeenCalledWith({ lat: 7.89, lng: -72.5 });
    });

    it('encuadra los puntos con el margen y centra con longitud primero', async () => {
      const { instancia, mapa } = await crear();

      instancia.ajustarA([{ lat: 1, lng: 2 }], 40);
      instancia.centrarEn({ lat: 3, lng: 4 });

      expect(mapa.ajustes).toHaveLength(1);
      expect((mapa.ajustes[0] as unknown[])[1]).toEqual({ padding: 40, animate: false });
      expect(mapa.centro).toEqual([4, 3]);
    });

    it('destruir suelta el mapa y los marcadores', async () => {
      const { instancia, mapa } = await crear();
      instancia.actualizar({
        marcadores: [{ id: 'd', posicion: { lat: 1, lng: 1 }, titulo: 'Destino', estilo: 'destino' }],
        lineas: [],
      });

      instancia.destruir();

      expect(mapa.removido).toBe(true);
      expect(marcadores[0].quitado).toBe(true);
    });
  });
});
