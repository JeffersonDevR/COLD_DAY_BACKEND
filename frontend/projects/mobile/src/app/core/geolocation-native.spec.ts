import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { MobileGeolocationService, errorDeUbicacionNativa } from './geolocation-native';
import {
  MENSAJE_GPS_APAGADO,
  MENSAJE_PERMISO_DENEGADO_NATIVO,
  MENSAJE_TIEMPO_AGOTADO,
  MENSAJE_UBICACION_DESCONOCIDA,
  mensajeErrorGeolocation,
} from '@core/service/geolocation.service';

const mocks = vi.hoisted(() => ({
  nativo: true,
  checkPermissions: vi.fn(),
  requestPermissions: vi.fn(),
  getCurrentPosition: vi.fn(),
  watchPosition: vi.fn(),
  clearWatch: vi.fn(),
}));

vi.mock('@capacitor/core', () => ({
  Capacitor: { isNativePlatform: () => mocks.nativo },
}));

vi.mock('@capacitor/geolocation', () => ({
  Geolocation: {
    checkPermissions: mocks.checkPermissions,
    requestPermissions: mocks.requestPermissions,
    getCurrentPosition: mocks.getCurrentPosition,
    watchPosition: mocks.watchPosition,
    clearWatch: mocks.clearWatch,
  },
}));

const POSICION = { coords: { latitude: 7.89, longitude: -72.5 } };

function servicio(): MobileGeolocationService {
  return TestBed.inject(MobileGeolocationService);
}

describe('MobileGeolocationService (nativo)', () => {
  beforeEach(() => {
    mocks.nativo = true;
    Object.values(mocks).forEach((m) => typeof m === 'function' && 'mockReset' in m && m.mockReset());
    mocks.checkPermissions.mockResolvedValue({ location: 'granted', coarseLocation: 'granted' });
    mocks.getCurrentPosition.mockResolvedValue(POSICION);
  });

  it('devuelve la posición con el permiso concedido', async () => {
    expect(await firstValueFrom(servicio().obtenerPosicion())).toEqual({ latitud: 7.89, longitud: -72.5 });
    expect(mocks.requestPermissions).not.toHaveBeenCalled();
  });

  it('acepta la ubicación aproximada', async () => {
    mocks.checkPermissions.mockResolvedValue({ location: 'prompt', coarseLocation: 'granted' });

    expect(await firstValueFrom(servicio().obtenerPosicion())).toEqual({ latitud: 7.89, longitud: -72.5 });
  });

  it('pide el permiso y explica qué hacer si lo niegan', async () => {
    mocks.checkPermissions.mockResolvedValue({ location: 'prompt', coarseLocation: 'prompt' });
    mocks.requestPermissions.mockResolvedValue({ location: 'denied', coarseLocation: 'denied' });

    await expect(firstValueFrom(servicio().obtenerPosicion())).rejects.toThrow(MENSAJE_PERMISO_DENEGADO_NATIVO);
  });

  it('con el GPS apagado lo dice', async () => {
    mocks.getCurrentPosition.mockRejectedValue({ message: 'Location services are not enabled' });

    const error = await firstValueFrom(servicio().obtenerPosicion()).catch((e: unknown) => e);

    expect(mensajeErrorGeolocation(error)).toBe(MENSAJE_GPS_APAGADO);
  });

  it('tras un tiempo agotado reintenta sin alta precisión', async () => {
    mocks.getCurrentPosition.mockRejectedValueOnce({ message: 'Timeout expired' }).mockResolvedValueOnce(POSICION);

    expect(await firstValueFrom(servicio().obtenerPosicion())).toEqual({ latitud: 7.89, longitud: -72.5 });
    expect(mocks.getCurrentPosition).toHaveBeenLastCalledWith(
      expect.objectContaining({ enableHighAccuracy: false }),
    );
  });

  it('el reporte continuo usa el plugin y suelta la vigilancia al cancelar', async () => {
    let avisar: (posicion: typeof POSICION | null, error?: unknown) => void = () => undefined;
    mocks.watchPosition.mockImplementation(async (_opciones: unknown, callback: typeof avisar) => {
      avisar = callback;
      return 'vigilancia-1';
    });
    const recibidas: unknown[] = [];

    const suscripcion = servicio().vigilarPosicion().subscribe((punto) => recibidas.push(punto));
    await vi.waitFor(() => expect(mocks.watchPosition).toHaveBeenCalled());
    avisar(POSICION);
    suscripcion.unsubscribe();
    await vi.waitFor(() => expect(mocks.clearWatch).toHaveBeenCalledWith({ id: 'vigilancia-1' }));

    expect(recibidas).toEqual([{ latitud: 7.89, longitud: -72.5 }]);
  });
});

describe('errorDeUbicacionNativa', () => {
  it('no afirma un motivo que no conoce', () => {
    expect(errorDeUbicacionNativa({ message: 'algo raro' }).message).toBe(MENSAJE_UBICACION_DESCONOCIDA);
    expect(errorDeUbicacionNativa(undefined).message).toBe(MENSAJE_UBICACION_DESCONOCIDA);
    expect(errorDeUbicacionNativa({ message: 'Timeout' }).message).toBe(MENSAJE_TIEMPO_AGOTADO);
  });
});
