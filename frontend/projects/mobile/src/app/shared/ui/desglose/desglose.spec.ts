import { TestBed } from '@angular/core/testing';
import { DesgloseComponent } from './desglose';

describe('DesgloseComponent', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('pinta filas, chip de estado, nota y total', () => {
    const fixture = TestBed.createComponent(DesgloseComponent);
    fixture.componentRef.setInput('filas', [
      {
        nombre: 'Visita',
        valor: '$ 20.000',
        valorTestId: 'v',
        visita: true,
        estado: { texto: 'Pagada', tono: 'ok' },
        notas: [{ texto: 'Nota corta', tono: 'ok', testId: 'n' }],
      },
    ]);
    fixture.componentRef.setInput('total', { etiqueta: 'Total', valor: '$ 1', valorTestId: 't' });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.querySelector('.cd-chip--ok')?.textContent).toContain('Pagada');
    expect(el.querySelector('[data-testid="v"]')?.textContent).toContain('$ 20.000');
    expect(el.querySelector('[data-testid="n"]')?.textContent).toContain('Nota corta');
    expect(el.querySelector('[data-testid="t"]')?.textContent).toContain('$ 1');
    expect(el.querySelector('[data-testid="saldo-por-pagar"]')).toBeNull();
  });
});
