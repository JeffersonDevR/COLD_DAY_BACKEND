import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideIonicAngular } from '@ionic/angular';
import { DocumentoVista, DocumentosListaComponent } from './documentos-lista';

function iso(diasDesdeHoy: number): string {
  const f = new Date();
  f.setDate(f.getDate() + diasDesdeHoy);
  const mes = String(f.getMonth() + 1).padStart(2, '0');
  const dia = String(f.getDate()).padStart(2, '0');
  return `${f.getFullYear()}-${mes}-${dia}`;
}

function montar(
  documentos: DocumentoVista[],
  inputs: {
    puedeAdjuntar?: boolean; puedeReemplazar?: boolean; adjuntando?: string | null;
    puedeVer?: boolean; viendo?: ReadonlySet<string>;
  } = {},
): ComponentFixture<DocumentosListaComponent> {
  TestBed.configureTestingModule({ providers: [provideIonicAngular()] });
  const fixture = TestBed.createComponent(DocumentosListaComponent);
  fixture.componentRef.setInput('documentos', documentos);
  for (const [clave, valor] of Object.entries(inputs)) fixture.componentRef.setInput(clave, valor);
  fixture.detectChanges();
  return fixture;
}

const texto = (f: ComponentFixture<unknown>, testId: string): string =>
  (f.nativeElement.querySelector(`[data-testid="${testId}"]`) as HTMLElement | null)?.textContent ?? '';

describe('DocumentosListaComponent', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('cada documento es su propia tarjeta con su título', () => {
    const f = montar([
      { id: 'a', titulo: 'RUT' },
      { id: 'b', titulo: 'Cámara de Comercio' },
    ]);

    expect(f.nativeElement.querySelectorAll('article')).toHaveLength(2);
    expect(texto(f, 'documento-a')).toContain('RUT');
    expect(texto(f, 'documento-b')).toContain('Cámara de Comercio');
  });

  it('marca Vencido en un documento vencido y Por vencer en uno que vence pronto', () => {
    const f = montar([
      { id: 'v', titulo: 'Cédula', vencimiento: iso(-3) },
      { id: 'p', titulo: 'Matrícula', vencimiento: iso(10) },
      { id: 'o', titulo: 'RUT', vencimiento: iso(200) },
    ]);

    expect(texto(f, 'vigencia-v')).toContain('Vencido');
    expect(texto(f, 'vigencia-p')).toContain('Por vencer');
    expect(texto(f, 'vigencia-o')).toContain('Vigente');
  });

  it('un documento sin vencimiento no muestra chip de vigencia ni "Vence"', () => {
    const f = montar([{ id: 'x', titulo: 'RUT' }]);

    expect(f.nativeElement.querySelector('[data-testid="vigencia-x"]')).toBeNull();
    expect(texto(f, 'documento-x')).not.toContain('Vence');
  });

  it('muestra el estado de validación y las observaciones cuando las hay', () => {
    const f = montar([
      {
        id: 'r',
        titulo: 'Antecedentes',
        estadoTexto: 'Rechazado',
        estadoTono: 'cerrada',
        observaciones: 'Ilegible, vuelve a declararlo.',
      },
    ]);

    expect(texto(f, 'estado-r')).toContain('Rechazado');
    expect(texto(f, 'documento-r')).toContain('Ilegible, vuelve a declararlo.');
  });

  it('muestra la fecha de expedición y la de vencimiento en formato legible', () => {
    const f = montar([{ id: 'f', titulo: 'Cédula', expedicion: '2026-01-15', vencimiento: '2030-05-20' }]);
    const t = texto(f, 'documento-f');

    expect(t).toContain('Expide');
    expect(t).toContain('Vence');
    expect(t).not.toContain('2030-05-20');
  });

  describe('archivos', () => {
    const pdf = () => new File(['x'], 'rut.pdf', { type: 'application/pdf' });
    const selectores = (f: ComponentFixture<unknown>) => f.nativeElement.querySelectorAll('cd-selector-archivo');

    it('dice si cada documento tiene archivo y no inventa nada si el dato no llega', () => {
      const f = montar([
        { id: 'a', titulo: 'RUT', tieneArchivo: true },
        { id: 'b', titulo: 'Cédula', tieneArchivo: false },
        { id: 'c', titulo: 'Otro' },
      ]);

      expect(texto(f, 'archivo-a')).toBe('Archivo cargado');
      expect(texto(f, 'archivo-b')).toBe('Sin archivo');
      expect(f.nativeElement.querySelector('[data-testid="archivo-c"]')).toBeNull();
    });

    it('ofrece «Adjuntar archivo» solo a los documentos sin archivo y solo si se puede', () => {
      const docs = [{ id: 'a', titulo: 'RUT', tieneArchivo: true }, { id: 'b', titulo: 'Cédula', tieneArchivo: false }];

      expect(selectores(montar(docs))).toHaveLength(0);
      TestBed.resetTestingModule();
      const f = montar(docs, { puedeAdjuntar: true });
      expect(selectores(f)).toHaveLength(1);
      expect(f.nativeElement.querySelector('[data-testid="documento-b"] cd-selector-archivo')).not.toBeNull();
    });

    it('con puedeReemplazar ofrece «Reemplazar archivo» en los que ya tienen', () => {
      const f = montar([{ id: 'a', titulo: 'RUT', tieneArchivo: true }], { puedeAdjuntar: true, puedeReemplazar: true });

      expect(selectores(f)).toHaveLength(1);
      expect(f.nativeElement.textContent).toContain('Reemplazar archivo');
    });

    it('emite adjuntar con el id del documento y el archivo elegido', () => {
      const f = montar([{ id: 'b', titulo: 'Cédula', tieneArchivo: false }], { puedeAdjuntar: true });
      const emitidos: { id: string; archivo: File }[] = [];
      f.componentInstance.adjuntar.subscribe((e) => emitidos.push(e));
      const archivo = pdf();

      const entrada = f.nativeElement.querySelector('input[type="file"]') as HTMLInputElement;
      Object.defineProperty(entrada, 'files', { value: [archivo], configurable: true });
      entrada.dispatchEvent(new Event('change'));

      expect(emitidos).toEqual([{ id: 'b', archivo }]);
    });

    it('mientras sube ese documento muestra «Subiendo…» y bloquea el botón', () => {
      const f = montar([{ id: 'b', titulo: 'Cédula', tieneArchivo: false }], { puedeAdjuntar: true, adjuntando: 'b' });

      expect(f.nativeElement.textContent).toContain('Subiendo…');
      expect((f.nativeElement.querySelector('[data-testid="archivo-elegir"]') as HTMLIonButtonElement).disabled).toBe(true);
    });
  });

  describe('abrir el propio archivo', () => {
    const botones = (f: ComponentFixture<unknown>) =>
      Array.from(f.nativeElement.querySelectorAll('button[data-ver-archivo], ion-button[data-ver-archivo]')) as HTMLElement[];

    it('ofrece «Ver archivo» solo en los documentos con archivo y solo si se puede', () => {
      const docs = [
        { id: 'a', titulo: 'RUT', tieneArchivo: true },
        { id: 'b', titulo: 'Cédula', tieneArchivo: false },
        { id: 'c', titulo: 'Otro' },
      ];
      expect(botones(montar(docs))).toHaveLength(0);
      TestBed.resetTestingModule();

      const f = montar(docs, { puedeVer: true });
      expect(botones(f)).toHaveLength(1);
      expect(botones(f)[0].getAttribute('aria-label')).toBe('Ver archivo de RUT');
      expect(f.nativeElement.querySelector('[data-testid="documento-a"] [data-ver-archivo]')).not.toBeNull();
    });

    it('emite ver con el id del documento', () => {
      const f = montar([{ id: 'a', titulo: 'RUT', tieneArchivo: true }], { puedeVer: true });
      const emitidos: string[] = [];
      f.componentInstance.ver.subscribe((id) => emitidos.push(id));

      botones(f)[0].click();

      expect(emitidos).toEqual(['a']);
    });

    it('mientras llega el enlace de ese documento bloquea el botón', () => {
      const f = montar([{ id: 'a', titulo: 'RUT', tieneArchivo: true }], { puedeVer: true, viendo: new Set(['a']) });

      expect((botones(f)[0] as HTMLIonButtonElement).disabled).toBe(true);
    });
  });
});
