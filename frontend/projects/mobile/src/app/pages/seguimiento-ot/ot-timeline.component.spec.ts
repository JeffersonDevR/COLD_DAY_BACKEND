import { formatDate } from '@angular/common';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideIonicAngular } from '@ionic/angular';
import { EstadoOt, HistorialOtItem } from '@core/models/common.models';
import { ETIQUETA_ESTADO_OT } from '@core/service/estado-ot';
import { OtTimelineComponent } from './ot-timeline.component';

function montar(estadoActual: EstadoOt, historial: HistorialOtItem[]) {
  TestBed.configureTestingModule({
    imports: [OtTimelineComponent],
    providers: [provideIonicAngular()],
  });
  const fixture = TestBed.createComponent(OtTimelineComponent);
  fixture.componentRef.setInput('estadoActual', estadoActual);
  fixture.componentRef.setInput('historial', historial);
  fixture.detectChanges();
  return { fixture, raiz: fixture.nativeElement as HTMLElement };
}

/** Monta y despliega el ciclo: los pasos solo existen abierto. */
function montarAbierto(estadoActual: EstadoOt, historial: HistorialOtItem[]) {
  const { fixture, raiz } = montar(estadoActual, historial);
  raiz.querySelector<HTMLButtonElement>('[data-testid="timeline-resumen"]')!.click();
  fixture.detectChanges();
  return raiz;
}

const paso = (raiz: HTMLElement, estado: EstadoOt) =>
  raiz.querySelector(`[data-testid="timeline-paso-${estado}"]`)!;

const horaDe = (raiz: HTMLElement, estado: EstadoOt) =>
  paso(raiz, estado).querySelector('.cd-timeline__hora')?.textContent?.trim() ?? null;

const entrada = (estado: EstadoOt, fecha: string): HistorialOtItem => ({ estado, fecha });

const corta = (fecha: string) => formatDate(fecha, 'short', TestBed.inject(LOCALE_ID));

describe('OtTimelineComponent (progreso vertical)', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('pone la hora en los pasos alcanzados', () => {
    const raiz = montarAbierto('EN_CAMINO', [
      entrada('SOLICITADA', '2026-11-03T10:00:00Z'),
      entrada('EN_CAMINO', '2026-11-03T11:30:00Z'),
    ]);

    expect(horaDe(raiz, 'SOLICITADA')).toBe(corta('2026-11-03T10:00:00Z'));
    expect(horaDe(raiz, 'EN_CAMINO')).toBe(corta('2026-11-03T11:30:00Z'));
    expect(horaDe(raiz, 'ASIGNADA')).toBeNull();
  });

  const vieja = '2026-11-03T10:00:00Z';
  const nueva = '2026-11-05T10:00:00Z';

  it.each([
    ['en orden', [vieja, nueva]],
    ['al revés', [nueva, vieja]],
  ])('con un estado repetido usa la más reciente (%s)', (_caso, fechas) => {
    const raiz = montarAbierto(
      'ASIGNADA',
      fechas.map((fecha) => entrada('ASIGNADA', fecha)),
    );

    expect(horaDe(raiz, 'ASIGNADA')).toBe(corta(nueva));
  });

  it('un paso no alcanzado no muestra hora', () => {
    const raiz = montarAbierto('BUSCANDO_TECNICO', [entrada('ASIGNADA', vieja)]);

    expect(horaDe(raiz, 'ASIGNADA')).toBeNull();
  });

  it('el historial sigue plegado', () => {
    const raiz = montarAbierto('ASIGNADA', [entrada('ASIGNADA', vieja)]);

    const historial = raiz.querySelector('[data-testid="timeline-historial"]')!;
    expect(historial).not.toBeNull();
    expect(historial.hasAttribute('open')).toBe(false);
  });

  it('cerrado por defecto: muestra solo el paso actual', () => {
    const { raiz } = montar('EN_REPARACION', [entrada('EN_REPARACION', '2026-11-03T12:00:00Z')]);

    const resumen = raiz.querySelector('[data-testid="timeline-resumen"]')!;
    expect(resumen.getAttribute('aria-expanded')).toBe('false');
    expect(raiz.querySelector('[data-testid="timeline-actual"]')!.textContent).toContain('Servicio en ejecución');
    const progreso = raiz.querySelector('[data-testid="timeline-progreso"]')!.textContent!;
    expect(progreso).toContain('Paso 6 de 7');
    expect(progreso).toContain(corta('2026-11-03T12:00:00Z'));
    expect(raiz.querySelector('[data-testid="timeline-pasos"]')).toBeNull();
    expect(raiz.querySelector('[data-testid="timeline-historial"]')).toBeNull();
  });

  it('al tocar el resumen despliega los siete pasos y al volver a tocarlo los pliega', () => {
    const { fixture, raiz } = montar('EN_CAMINO', []);
    const resumen = raiz.querySelector<HTMLButtonElement>('[data-testid="timeline-resumen"]')!;

    resumen.click();
    fixture.detectChanges();
    expect(resumen.getAttribute('aria-expanded')).toBe('true');
    expect(raiz.querySelectorAll('[data-testid^="timeline-paso-"]').length).toBe(7);

    resumen.click();
    fixture.detectChanges();
    expect(resumen.getAttribute('aria-expanded')).toBe('false');
    expect(raiz.querySelector('[data-testid="timeline-pasos"]')).toBeNull();
  });

  it('una orden finalizada está en el paso 7 de 7', () => {
    const { raiz } = montar('FINALIZADA', []);

    expect(raiz.querySelector('[data-testid="timeline-progreso"]')!.textContent).toContain('Paso 7 de 7');
  });

  it.each(['CANCELADA', 'DISPUTADA', 'SIN_TECNICOS_DISPONIBLES'] as EstadoOt[])(
    'fuera del ciclo (%s) nombra el estado y no muestra progreso',
    (estado) => {
      const { raiz } = montar(estado, []);

      expect(raiz.querySelector('[data-testid="timeline-actual"]')!.textContent).toContain(
        ETIQUETA_ESTADO_OT[estado],
      );
      expect(raiz.querySelector('[data-testid="timeline-progreso"]')).toBeNull();
    },
  );
});
