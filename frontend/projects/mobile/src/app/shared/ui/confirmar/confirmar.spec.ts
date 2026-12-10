import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideIonicAngular } from '@ionic/angular';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmarComponent } from './confirmar';

function setup(pedirMedio: boolean) {
  TestBed.configureTestingModule({
    imports: [ConfirmarComponent],
    providers: [provideIonicAngular()],
  });
  const fixture: ComponentFixture<ConfirmarComponent> = TestBed.createComponent(ConfirmarComponent);
  fixture.componentRef.setInput('titulo', '¿Pagar la visita?');
  fixture.componentRef.setInput('texto', 'El técnico podrá iniciar el desplazamiento.');
  fixture.componentRef.setInput('accion', 'Pagar');
  fixture.componentRef.setInput('valor', '$ 50.000 COP');
  fixture.componentRef.setInput('pedirMedio', pedirMedio);
  const confirmar = vi.fn();
  const cerrar = vi.fn();
  fixture.componentInstance.confirmar.subscribe(confirmar);
  fixture.componentInstance.cerrar.subscribe(cerrar);
  fixture.detectChanges();
  const nodo = (id: string) =>
    fixture.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLButtonElement | null;
  const tocar = (id: string) => {
    nodo(id)!.click();
    fixture.detectChanges();
  };
  return { fixture, nodo, tocar, confirmar, cerrar };
}

describe('ConfirmarComponent', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('es un diálogo que muestra el valor y la consecuencia', () => {
    const { fixture } = setup(false);

    expect(fixture.nativeElement.querySelector('[role="dialog"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('$ 50.000 COP');
    expect(fixture.nativeElement.textContent).toContain('iniciar el desplazamiento');
  });

  it('sin medio de pago confirma de una', () => {
    const { tocar, confirmar } = setup(false);

    tocar('confirmar-aceptar');

    expect(confirmar).toHaveBeenCalledWith(null);
  });

  it('no preselecciona el medio y no confirma hasta elegirlo', () => {
    const { nodo, tocar, confirmar } = setup(true);

    expect(nodo('medio-efectivo')!.getAttribute('aria-pressed')).toBe('false');
    expect(nodo('medio-transferencia')!.getAttribute('aria-pressed')).toBe('false');
    expect(nodo('confirmar-aceptar')!.disabled).toBe(true);
    expect(nodo('confirmar-falta-medio')).not.toBeNull();
    tocar('confirmar-aceptar');
    expect(confirmar).not.toHaveBeenCalled();

    tocar('medio-transferencia');
    tocar('confirmar-aceptar');

    expect(confirmar).toHaveBeenCalledWith('TRANSFERENCIA');
  });

  it('«Volver» cierra sin confirmar', () => {
    const { tocar, cerrar, confirmar } = setup(true);

    tocar('confirmar-volver');

    expect(cerrar).toHaveBeenCalled();
    expect(confirmar).not.toHaveBeenCalled();
  });
});
