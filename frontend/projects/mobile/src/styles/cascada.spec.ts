/**
 * Guardas de cascada en las hojas globales: jsdom no aplica estos estilos, así
 * que un selector huérfano o una especificidad perdida no rompe ningún spec de
 * pantalla. Aquí se lee el CSS como texto y se resuelve la última regla que
 * nombra exactamente al selector.
 */
// El spec corre en Node (vitest): fs existe aunque el tsconfig no traiga sus tipos.
const MODULO_FS: string = 'node:fs';
const RUTA = 'projects/mobile/src/styles/pantallas.css';

interface Fs {
  readFileSync(ruta: string, codificacion: string): string;
}

interface Regla {
  selectores: string[];
  cuerpo: string;
}

let reglas: Regla[] = [];

beforeAll(async () => {
  const fs = (await import(/* @vite-ignore */ MODULO_FS)) as Fs;
  const css = fs.readFileSync(RUTA, 'utf-8').replace(/\/\*[\s\S]*?\*\//g, '');
  reglas = [...css.matchAll(/([^{}]+)\{([^{}]*)\}/g)].map((m) => ({
    selectores: m[1].split(',').map((sel: string) => sel.trim()).filter(Boolean),
    cuerpo: m[2],
  }));
});

/** Valor efectivo de `propiedad` para un selector exacto (la última regla gana). */
function valor(selector: string, propiedad: string): string | null {
  let ultimo: string | null = null;
  for (const regla of reglas) {
    if (!regla.selectores.includes(selector)) continue;
    const m = regla.cuerpo.match(new RegExp(`(?:^|;|\\s)${propiedad}\\s*:\\s*([^;]+)`));
    if (m) ultimo = m[1].trim();
  }
  return ultimo;
}

describe('cascada de pantallas.css', () => {
  it('lee la hoja completa', () => {
    expect(reglas.length).toBeGreaterThan(200);
  });

  it('la identidad de la oferta es una fila, no hereda la tarjeta del historial', () => {
    expect(valor('.cd-oferta__identidad', 'display')).toBe('flex');
    expect(valor('.cd-oferta__identidad', 'border')).toBeNull();
    expect(valor('.cd-oferta__identidad', 'width')).toBeNull();
  });

  it('el nodo del paso actual en el resumen gana sobre el nodo base', () => {
    expect(valor('.cd-timeline__resumen .cd-timeline__nodo--actual', 'background')).toBe(
      'var(--ion-color-primary)',
    );
  });
});
