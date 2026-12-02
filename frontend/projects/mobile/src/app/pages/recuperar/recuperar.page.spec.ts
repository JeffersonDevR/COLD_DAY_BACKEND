import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { provideIonicAngular } from '@ionic/angular';
import { FormGroup } from '@angular/forms';
import { NEVER, Observable, of, throwError } from 'rxjs';
import { UsuariosApi } from '@core/service/usuarios-api';
import { RecuperarPage } from './recuperar.page';

/** Miembros protected que ejercitan los tests. */
interface RecuperarInternals {
  readonly form: FormGroup;
  enviar(): void;
}

type Respuesta = Observable<{ mensaje: string }>;

function setup(respuesta: Respuesta = of({ mensaje: 'ok' })) {
  const usuariosApi = { solicitarRecuperacion: vi.fn((_correo: string) => respuesta) };

  TestBed.configureTestingModule({
    imports: [RecuperarPage],
    providers: [provideIonicAngular(), provideRouter([]), { provide: UsuariosApi, useValue: usuariosApi }],
  });

  const fixture: ComponentFixture<RecuperarPage> = TestBed.createComponent(RecuperarPage);
  fixture.detectChanges();
  const page = fixture.componentInstance as unknown as RecuperarInternals;
  return { fixture, page, usuariosApi };
}

const nodo = (fixture: ComponentFixture<RecuperarPage>, id: string): HTMLElement | null =>
  fixture.nativeElement.querySelector(`[data-testid="${id}"]`);

describe('RecuperarPage móvil', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('envía el correo y muestra el mensaje neutro', () => {
    const { fixture, page, usuariosApi } = setup();

    page.form.setValue({ correo: 'ana@correo.co' });
    page.enviar();
    fixture.detectChanges();

    expect(usuariosApi.solicitarRecuperacion).toHaveBeenCalledWith('ana@correo.co');
    const enviado = nodo(fixture, 'recuperar-enviado');
    expect(enviado?.getAttribute('role')).toBe('status');
    expect(enviado?.textContent).toContain('Si el correo está registrado');
    expect(nodo(fixture, 'recuperar-error')).toBeNull();
  });

  it('no envía con un correo inválido y marca el campo', () => {
    const { fixture, page, usuariosApi } = setup();

    page.form.setValue({ correo: 'ana@' });
    page.enviar();
    fixture.detectChanges();

    expect(usuariosApi.solicitarRecuperacion).not.toHaveBeenCalled();
    expect(nodo(fixture, 'recuperar-correo')?.getAttribute('aria-invalid')).toBe('true');
    expect(nodo(fixture, 'recuperar-correo-error')?.textContent).toContain('correo válido');
  });

  it('un error de red no se muestra como éxito', () => {
    const { fixture, page } = setup(throwError(() => new HttpErrorResponse({ status: 0 })));

    page.form.setValue({ correo: 'ana@correo.co' });
    page.enviar();
    fixture.detectChanges();

    expect(nodo(fixture, 'recuperar-enviado')).toBeNull();
    expect(nodo(fixture, 'recuperar-error')?.getAttribute('role')).toBe('alert');
    expect(nodo(fixture, 'recuperar-enviar')).not.toBeNull();
  });

  it('bloquea el doble envío mientras la solicitud está en vuelo', () => {
    const { fixture, page, usuariosApi } = setup(NEVER);

    page.form.setValue({ correo: 'ana@correo.co' });
    page.enviar();
    page.enviar();
    fixture.detectChanges();

    expect(usuariosApi.solicitarRecuperacion).toHaveBeenCalledTimes(1);
    expect(nodo(fixture, 'recuperar-enviar')?.getAttribute('aria-busy')).toBe('true');
  });

  it('tiene volver al login', () => {
    const { fixture } = setup();

    const volver = fixture.nativeElement.querySelector('ion-back-button');
    expect(volver?.getAttribute('aria-label')).toBe('Volver');
    expect(volver?.getAttribute('defaulthref') ?? (volver as { defaultHref?: string }).defaultHref).toBe('/login');
  });
});
