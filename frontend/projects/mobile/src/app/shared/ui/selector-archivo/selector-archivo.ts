import { ChangeDetectionStrategy, Component, ElementRef, input, output, signal, viewChild } from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular';

const TIPOS_PERMITIDOS = ['image/jpeg', 'image/png', 'application/pdf'] as const;
const EXTENSIONES_PERMITIDAS = ['jpg', 'jpeg', 'png', 'pdf'] as const;
const MAXIMO_BYTES = 10 * 1024 * 1024;

/**
 * Revisa el archivo antes de subirlo (el servidor lo vuelve a validar por contenido). Los textos son
 * los mismos del servidor para que el usuario vea el mismo mensaje se rechace donde se rechace.
 * Si el sistema no informa el tipo MIME (algunos Android), decide la extensión.
 */
export function validarArchivo(archivo: File): string | null {
  if (archivo.size === 0) return 'El archivo está vacío';
  if (archivo.size > MAXIMO_BYTES) return 'El archivo supera 10 MB';
  const extension = archivo.name.split('.').pop()?.toLowerCase() ?? '';
  const tipoValido = archivo.type
    ? (TIPOS_PERMITIDOS as readonly string[]).includes(archivo.type)
    : (EXTENSIONES_PERMITIDAS as readonly string[]).includes(extension);
  return tipoValido ? null : 'Solo se aceptan archivos JPG, PNG o PDF';
}

function tamanoLegible(bytes: number): string {
  return bytes >= 1024 * 1024
    ? `${(bytes / (1024 * 1024)).toLocaleString('es-CO', { maximumFractionDigits: 1 })} MB`
    : `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

/**
 * Elegir un archivo (JPG, PNG o PDF, máx. 10 MB) para adjuntarlo. El `<input type="file">` no fuerza
 * la cámara: Android ofrece cámara, galería o archivos, y la cámara sola no entrega PDFs.
 * Solo emite archivos válidos; el que no cumple se explica junto al botón.
 */
@Component({
  selector: 'cd-selector-archivo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [IonButton, IonIcon],
  template: `
    <div class="cd-archivo">
      @if (archivo(); as elegido) {
        <p class="cd-archivo__nombre" data-testid="archivo-elegido">
          <ion-icon name="document-attach-outline" aria-hidden="true"></ion-icon>
          {{ elegido.name }} · {{ tamano(elegido) }}
        </p>
        <ion-button
          fill="clear"
          size="small"
          [disabled]="deshabilitado()"
          [attr.aria-label]="'Quitar ' + elegido.name"
          (click)="quitar()"
          data-testid="archivo-quitar"
        >
          Quitar
        </ion-button>
      } @else {
        <ion-button
          fill="outline"
          [disabled]="deshabilitado()"
          (click)="abrir()"
          data-testid="archivo-elegir"
        >
          <ion-icon slot="start" name="attach-outline" aria-hidden="true"></ion-icon>
          {{ etiqueta() }}
        </ion-button>
      }
      @if (error(); as mensaje) {
        <p class="cd-field-error" role="alert" data-testid="archivo-error">{{ mensaje }}</p>
      }
      <input
        #entrada
        type="file"
        accept="image/jpeg,image/png,application/pdf"
        class="cd-archivo__input"
        (change)="alElegir($event)"
      />
    </div>
  `,
})
export class SelectorArchivoComponent {
  readonly etiqueta = input('Adjuntar archivo');
  readonly deshabilitado = input(false);
  /** Emite el archivo y vuelve a ofrecer el botón: para quien lo sube al instante (adjuntar a un documento). */
  readonly limpiarAlElegir = input(false);

  /** Solo archivos que pasaron la validación. */
  readonly elegido = output<File>();
  readonly rechazado = output<string>();
  /** El usuario quitó el archivo ya elegido. */
  readonly quitado = output<void>();

  protected readonly archivo = signal<File | null>(null);
  protected readonly error = signal<string | null>(null);
  private readonly entrada = viewChild<ElementRef<HTMLInputElement>>('entrada');

  protected abrir(): void {
    this.entrada()?.nativeElement.click();
  }

  protected alElegir(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    const seleccionado = entrada.files?.[0];
    entrada.value = '';
    if (!seleccionado) return;

    const problema = validarArchivo(seleccionado);
    if (problema) {
      this.error.set(problema);
      this.rechazado.emit(problema);
      return;
    }
    this.error.set(null);
    this.archivo.set(seleccionado);
    this.elegido.emit(seleccionado);
    if (this.limpiarAlElegir()) this.limpiar();
  }

  protected quitar(): void {
    this.limpiar();
    this.quitado.emit();
  }

  /** Lo llama quien sube después de guardar, para dejar el selector listo otra vez. */
  limpiar(): void {
    this.archivo.set(null);
    this.error.set(null);
  }

  protected tamano(archivo: File): string {
    return tamanoLegible(archivo.size);
  }
}
