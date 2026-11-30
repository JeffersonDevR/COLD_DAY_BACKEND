import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideIonicAngular } from '@ionic/angular';
import { SelectorArchivoComponent, validarArchivo } from './selector-archivo';

const DIEZ_MB = 10 * 1024 * 1024;

function archivo(nombre: string, tipo: string, tamano = 1024): File {
  const f = new File(['x'], nombre, { type: tipo });
  Object.defineProperty(f, 'size', { value: tamano });
  return f;
}

function montar(inputs: { deshabilitado?: boolean; etiqueta?: string; limpiarAlElegir?: boolean } = {}) {
  TestBed.configureTestingModule({ providers: [provideIonicAngular()] });
  const fixture: ComponentFixture<SelectorArchivoComponent> = TestBed.createComponent(SelectorArchivoComponent);
  for (const [clave, valor] of Object.entries(inputs)) fixture.componentRef.setInput(clave, valor);
  fixture.detectChanges();
  const elegidos: File[] = [];
  const rechazos: string[] = [];
  fixture.componentInstance.elegido.subscribe((f) => elegidos.push(f));
  fixture.componentInstance.rechazado.subscribe((m) => rechazos.push(m));
  const elegir = (f: File) => {
    const entrada = fixture.nativeElement.querySelector('input[type="file"]') as HTMLInputElement;
    Object.defineProperty(entrada, 'files', { value: [f], configurable: true });
    entrada.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  };
  const q = (id: string) => fixture.nativeElement.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;
  return { fixture, comp: fixture.componentInstance, elegidos, rechazos, elegir, q };
}

describe('validarArchivo', () => {
  it('acepta JPG, PNG y PDF hasta 10 MB exactos', () => {
    expect(validarArchivo(archivo('a.jpg', 'image/jpeg'))).toBeNull();
    expect(validarArchivo(archivo('a.png', 'image/png'))).toBeNull();
    expect(validarArchivo(archivo('a.pdf', 'application/pdf', DIEZ_MB))).toBeNull();
  });

  it('si el sistema no informa el tipo, decide por la extensión', () => {
    expect(validarArchivo(archivo('foto.JPG', ''))).toBeNull();
    expect(validarArchivo(archivo('doc.pdf', ''))).toBeNull();
    expect(validarArchivo(archivo('virus.exe', ''))).toBe('Solo se aceptan archivos JPG, PNG o PDF');
  });

  it('rechaza vacío, otro formato y más de 10 MB con el mismo texto que el servidor', () => {
    expect(validarArchivo(archivo('a.pdf', 'application/pdf', 0))).toBe('El archivo está vacío');
    expect(validarArchivo(archivo('a.txt', 'text/plain'))).toBe('Solo se aceptan archivos JPG, PNG o PDF');
    expect(validarArchivo(archivo('a.pdf', 'application/pdf', DIEZ_MB + 1))).toBe('El archivo supera 10 MB');
  });
});

describe('SelectorArchivoComponent', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('acepta cámara, galería o PDF: el input no fuerza la cámara', () => {
    const { fixture } = montar();
    const entrada = fixture.nativeElement.querySelector('input[type="file"]') as HTMLInputElement;

    expect(entrada.accept).toBe('image/jpeg,image/png,application/pdf');
    expect(entrada.hasAttribute('capture')).toBe(false);
  });

  it('un archivo válido se emite y se muestra su nombre y tamaño', () => {
    const { elegidos, rechazos, elegir, q } = montar();
    const pdf = archivo('cedula.pdf', 'application/pdf', 2048);

    elegir(pdf);

    expect(elegidos).toEqual([pdf]);
    expect(rechazos).toEqual([]);
    expect(q('archivo-elegido')?.textContent).toContain('cedula.pdf');
    expect(q('archivo-elegido')?.textContent).toContain('2 KB');
    expect(q('archivo-error')).toBeNull();
  });

  it('un archivo inválido no se emite: avisa con role=alert y no queda elegido', () => {
    const { elegidos, rechazos, elegir, q } = montar();

    elegir(archivo('nota.txt', 'text/plain'));

    expect(elegidos).toEqual([]);
    expect(rechazos).toEqual(['Solo se aceptan archivos JPG, PNG o PDF']);
    expect(q('archivo-error')?.getAttribute('role')).toBe('alert');
    expect(q('archivo-error')?.textContent).toContain('Solo se aceptan archivos JPG, PNG o PDF');
    expect(q('archivo-elegido')).toBeNull();
    expect(q('archivo-elegir')).not.toBeNull();
  });

  it('un archivo válido después de uno inválido limpia el error', () => {
    const { elegir, q } = montar();

    elegir(archivo('nota.txt', 'text/plain'));
    elegir(archivo('ok.png', 'image/png'));

    expect(q('archivo-error')).toBeNull();
    expect(q('archivo-elegido')?.textContent).toContain('ok.png');
  });

  it('«Quitar» limpia el archivo y vuelve a ofrecer elegir otro', () => {
    const { elegir, q, fixture } = montar();
    elegir(archivo('ok.png', 'image/png'));

    q('archivo-quitar')!.click();
    fixture.detectChanges();

    expect(q('archivo-elegido')).toBeNull();
    expect(q('archivo-elegir')).not.toBeNull();
  });

  it('limpiar() lo deja listo para el siguiente (lo usa quien sube después de guardar)', () => {
    const { elegir, q, fixture, comp } = montar();
    elegir(archivo('ok.png', 'image/png'));

    comp.limpiar();
    fixture.detectChanges();

    expect(q('archivo-elegido')).toBeNull();
  });

  it('deshabilitado bloquea el botón; la etiqueta es configurable', () => {
    const { q } = montar({ deshabilitado: true, etiqueta: 'Adjuntar comprobante' });

    expect((q('archivo-elegir') as HTMLIonButtonElement).disabled).toBe(true);
    expect(q('archivo-elegir')?.textContent).toContain('Adjuntar comprobante');
  });

  it('con limpiarAlElegir emite el archivo y vuelve a ofrecer el botón (para subir al instante)', () => {
    const { elegidos, elegir, q } = montar({ limpiarAlElegir: true });
    const pdf = archivo('cedula.pdf', 'application/pdf');

    elegir(pdf);

    expect(elegidos).toEqual([pdf]);
    expect(q('archivo-elegido')).toBeNull();
    expect(q('archivo-elegir')).not.toBeNull();
  });
});
