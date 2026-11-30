import { Subject, throwError } from 'rxjs';
import { crearAbridorArchivos, MENSAJE_ARCHIVO_ERROR, MENSAJE_VENTANA_BLOQUEADA } from './abrir-archivo';

function ventanaFalsa() {
  return { location: { href: 'about:blank' }, opener: {} as unknown, close: vi.fn() };
}

describe('crearAbridorArchivos', () => {
  it('abre la pestaña al hacer clic y le asigna el enlace cuando llega', () => {
    const ventana = ventanaFalsa();
    const abrirVentana = vi.fn(() => ventana);
    const avisar = vi.fn();
    const abridor = crearAbridorArchivos(avisar, abrirVentana);
    const enlace = new Subject<{ url: string }>();

    abridor.abrir('doc-1', () => enlace);

    expect(abrirVentana).toHaveBeenCalledTimes(1);
    expect(ventana.location.href).toBe('about:blank');
    expect(ventana.opener).toBeNull();
    expect(abridor.abriendo().has('doc-1')).toBe(true);

    enlace.next({ url: 'https://bucket.test/a.pdf?X-Amz-Expires=300' });
    enlace.complete();

    expect(ventana.location.href).toBe('https://bucket.test/a.pdf?X-Amz-Expires=300');
    expect(abridor.abriendo().has('doc-1')).toBe(false);
    expect(avisar).not.toHaveBeenCalled();
  });

  it('si falla la petición cierra la pestaña en blanco y avisa', () => {
    const ventana = ventanaFalsa();
    const avisar = vi.fn();
    const abridor = crearAbridorArchivos(avisar, () => ventana);

    abridor.abrir('doc-1', () => throwError(() => new Error('502')));

    expect(ventana.close).toHaveBeenCalledTimes(1);
    expect(avisar).toHaveBeenCalledWith(MENSAJE_ARCHIVO_ERROR);
    expect(MENSAJE_ARCHIVO_ERROR).toBe('No pudimos abrir el archivo. Inténtalo de nuevo.');
    expect(abridor.abriendo().has('doc-1')).toBe(false);
  });

  it('si el navegador bloquea la ventana avisa y no pide el enlace', () => {
    const avisar = vi.fn();
    const obtener = vi.fn();
    const abridor = crearAbridorArchivos(avisar, () => null);

    abridor.abrir('doc-1', obtener);

    expect(avisar).toHaveBeenCalledWith(MENSAJE_VENTANA_BLOQUEADA);
    expect(obtener).not.toHaveBeenCalled();
    expect(abridor.abriendo().size).toBe(0);
  });

  it('ignora un segundo clic mientras llega el enlace y no duplica la petición ni la pestaña', () => {
    const abrirVentana = vi.fn(() => ventanaFalsa());
    const enlace = new Subject<{ url: string }>();
    const obtener = vi.fn(() => enlace);
    const abridor = crearAbridorArchivos(vi.fn(), abrirVentana);

    abridor.abrir('doc-1', obtener);
    abridor.abrir('doc-1', obtener);

    expect(abrirVentana).toHaveBeenCalledTimes(1);
    expect(obtener).toHaveBeenCalledTimes(1);
  });

  it('permite abrir dos archivos distintos a la vez', () => {
    const abrirVentana = vi.fn(() => ventanaFalsa());
    const abridor = crearAbridorArchivos(vi.fn(), abrirVentana);

    abridor.abrir('doc-1', () => new Subject<{ url: string }>());
    abridor.abrir('doc-2', () => new Subject<{ url: string }>());

    expect(abrirVentana).toHaveBeenCalledTimes(2);
    expect(abridor.abriendo().size).toBe(2);
  });
});
