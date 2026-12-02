import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  IonBackButton,
  IonButton,
  IonButtons,
  IonContent,
  IonHeader,
  IonIcon,
  IonInput,
  IonItem,
  IonList,
  IonSpinner,
  IonToolbar,
} from '@ionic/angular';
import { mensajeErrorAccion } from '@core/alertas/mensaje-error';
import { UsuariosApi } from '@core/service/usuarios-api';

/**
 * Recuperar contraseña (NAVEGACION F1). Plantilla Auth: pide el correo y el
 * backend envía el enlace; el enlace abre la web `/recuperar?token=…`, donde se
 * crea la contraseña nueva. La confirmación es la misma exista o no la cuenta,
 * para no revelar qué correos están registrados.
 */
@Component({
  selector: 'app-mobile-recuperar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    IonBackButton,
    IonButton,
    IonButtons,
    IonContent,
    IonHeader,
    IonIcon,
    IonInput,
    IonItem,
    IonList,
    IonSpinner,
    IonToolbar,
  ],
  template: `
    <ion-header class="cd-header">
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/login" text="" aria-label="Volver"></ion-back-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>

    <ion-content class="cd-auth">
      <main class="cd-auth__inner">
        <header class="cd-auth__brand">
          <h1 class="cd-headline cd-auth__titulo">Recupera tu contraseña</h1>
          <p class="cd-tagline">Escribe el correo de tu cuenta y te enviamos un enlace para crear una nueva.</p>
        </header>

        @if (enviado()) {
          <section class="cd-auth__form cd-card" role="status" data-testid="recuperar-enviado">
            <p class="cd-auth__ok">
              <ion-icon name="mail-outline" aria-hidden="true"></ion-icon>
              <span>
                Si el correo está registrado, te llegará un enlace en unos minutos. Ábrelo y crea tu nueva
                contraseña.
              </span>
            </p>
            <p class="cd-auth__link">
              <a routerLink="/login" data-testid="recuperar-volver-login">Volver a iniciar sesión</a>
            </p>
          </section>
        } @else {
          <form class="cd-auth__form cd-card" [formGroup]="form" (ngSubmit)="enviar()" novalidate>
            <ion-list lines="none" class="cd-form">
              <ion-item>
                <ion-icon slot="start" name="mail-outline" aria-hidden="true"></ion-icon>
                <ion-input
                  formControlName="correo"
                  type="email"
                  inputmode="email"
                  autocomplete="email"
                  label="Correo"
                  labelPlacement="stacked"
                  data-testid="recuperar-correo"
                  [attr.aria-invalid]="correoInvalido()"
                  [attr.aria-describedby]="correoInvalido() ? 'recuperar-correo-error' : null"
                ></ion-input>
              </ion-item>
            </ion-list>

            @if (correoInvalido()) {
              <p class="cd-field-error" id="recuperar-correo-error" data-testid="recuperar-correo-error">
                Escribe un correo válido, por ejemplo nombre&#64;correo.co.
              </p>
            }

            @if (error(); as mensaje) {
              <p class="cd-auth__error" role="alert" data-testid="recuperar-error">
                <ion-icon name="alert-circle-outline" aria-hidden="true"></ion-icon>
                <span>{{ mensaje }}</span>
              </p>
            }

            <ion-button
              expand="block"
              type="submit"
              class="cd-cta"
              data-testid="recuperar-enviar"
              [attr.aria-busy]="enviando()"
              [disabled]="enviando()"
            >
              @if (enviando()) {
                <ion-spinner name="dots" aria-hidden="true"></ion-spinner>
                <span class="cd-cta__loading">Enviando…</span>
              } @else {
                Enviar enlace
              }
            </ion-button>
          </form>
        }
      </main>
    </ion-content>
  `,
})
export class RecuperarPage {
  private readonly usuariosApi = inject(UsuariosApi);

  protected readonly enviando = signal(false);
  protected readonly enviado = signal(false);
  protected readonly error = signal<string | null>(null);
  /** El error del campo solo aparece tras intentar enviar. */
  private readonly intentado = signal(false);

  protected readonly form = new FormGroup({
    correo: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.email] }),
  });

  protected correoInvalido(): boolean {
    return this.intentado() && this.form.controls.correo.invalid;
  }

  protected enviar(): void {
    if (this.enviando()) return;
    this.intentado.set(true);
    if (this.form.invalid) return;

    this.enviando.set(true);
    this.error.set(null);
    this.usuariosApi.solicitarRecuperacion(this.form.getRawValue().correo.trim()).subscribe({
      next: () => {
        this.enviando.set(false);
        this.enviado.set(true);
      },
      error: (err: unknown) => {
        this.enviando.set(false);
        this.error.set(mensajeErrorAccion(err));
      },
    });
  }
}
