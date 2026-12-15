import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import {
  AlertController,
  IonBackButton,
  IonButton,
  IonButtons,
  IonHeader,
  IonIcon,
  IonSpinner,
  IonToggle,
  IonToolbar,
} from '@ionic/angular';
import { catchError, of } from 'rxjs';
import { mensajeErrorAccion } from '@core/alertas/mensaje-error';
import { AuthService } from '@core/service/auth.service';
import { DocumentoLegalDto, LegalApi, RolLegal } from '@core/service/legal-api';
import { MobileToastService } from '../../core/toast.service';
import { ModoService } from '../../modo/modo.service';
import { PageComponent } from '../../shared/ui/page/page';

@Component({
  selector: 'app-mobile-privacidad',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    IonBackButton,
    IonButton,
    IonButtons,
    IonHeader,
    IonIcon,
    IonSpinner,
    IonToggle,
    IonToolbar,
    PageComponent,
  ],
  template: `
    <cd-page titulo="Privacidad y datos">
      <ion-header class="cd-header" cdHeader>
        <ion-toolbar>
          <ion-buttons slot="start">
            <ion-back-button defaultHref="/cuenta" text=""></ion-back-button>
          </ion-buttons>
        </ion-toolbar>
      </ion-header>

      <section class="cd-card">
        <p class="cd-eyebrow">Documentos legales vigentes</p>
        @if (cargando()) {
          <ion-spinner name="dots" aria-label="Cargando documentos"></ion-spinner>
        } @else if (documentos().length === 0) {
          <p class="cd-muted">
            Consulta nuestros
            <a href="/legal/terminos" target="_blank" rel="noopener">Términos y Condiciones</a>
            y la
            <a href="/legal/privacidad" target="_blank" rel="noopener">Política de Privacidad</a>.
          </p>
        } @else {
          @for (doc of documentos(); track doc.id) {
            <div class="cd-modo">
              <span class="cd-modo__texto">
                <span class="cd-modo__nombre">{{ doc.titulo }}</span>
                <span class="cd-modo__nota">Versión {{ doc.version }}</span>
              </span>
              <a [href]="doc.urlPublica" target="_blank" rel="noopener">Ver</a>
            </div>
          }
        }
      </section>

      @if (docComercial(); as comercial) {
        <section class="cd-card">
          <p class="cd-eyebrow">Comunicaciones comerciales</p>
          <ion-toggle
            [checked]="comunicacionesActivas()"
            [disabled]="guardandoComercial()"
            (ionChange)="alternarComunicaciones(comercial.id, $event.detail.checked)"
            data-testid="toggle-comunicaciones"
          >
            Autorizo el envío de notificaciones comerciales y promociones
          </ion-toggle>
        </section>
      }

      <section class="cd-card">
        <p class="cd-eyebrow">Eliminación de cuenta</p>
        <p class="cd-muted">
          Puedes solicitar la supresión y anonimización de tus datos personales según la Ley 1581 de 2012.
          Los registros históricos de órdenes y pagos se conservan de forma anonimizada por obligación legal.
        </p>
        <ion-button
          expand="block"
          color="danger"
          fill="outline"
          class="cd-cta"
          data-testid="eliminar-cuenta"
          [disabled]="eliminando()"
          (click)="confirmarEliminacion()"
        >
          @if (eliminando()) {
            <ion-spinner name="dots" aria-hidden="true"></ion-spinner>
          } @else {
            <ion-icon slot="start" name="trash-outline" aria-hidden="true"></ion-icon>
            Eliminar mi cuenta y datos personales
          }
        </ion-button>
      </section>
    </cd-page>
  `,
})
export class PrivacidadPage {
  private readonly legalApi = inject(LegalApi);
  private readonly auth = inject(AuthService);
  private readonly modos = inject(ModoService);
  private readonly alertCtrl = inject(AlertController);
  private readonly toast = inject(MobileToastService);
  private readonly router = inject(Router);

  protected readonly cargando = signal(true);
  protected readonly guardandoComercial = signal(false);
  protected readonly eliminando = signal(false);
  protected readonly comunicacionesActivas = signal(false);
  protected readonly documentos = signal<readonly DocumentoLegalDto[]>([]);
  protected readonly docComercial = computed(() =>
    this.documentos().find((d) => d.tipo === 'COMUNICACIONES_COMERCIALES') ?? null,
  );

  constructor() {
    const rol: RolLegal = this.modos.modoActual() ?? 'CLIENTE';
    this.legalApi
      .obtenerDocumentosVigentes(rol)
      .pipe(catchError(() => of([] as readonly DocumentoLegalDto[])))
      .subscribe((docs) => {
        this.documentos.set(docs);
        this.cargando.set(false);
      });
  }

  protected alternarComunicaciones(documentoLegalId: string, aceptado: boolean): void {
    this.guardandoComercial.set(true);
    this.legalApi.registrarConsentimientos([{ documentoLegalId, aceptado }]).subscribe({
      next: () => {
        this.comunicacionesActivas.set(aceptado);
        this.guardandoComercial.set(false);
        void this.toast.success('Preferencia guardada', 'Actualizamos tu autorización de comunicaciones.');
      },
      error: (err) => {
        this.guardandoComercial.set(false);
        void this.toast.error('No pudimos guardar', mensajeErrorAccion(err));
      },
    });
  }

  protected async confirmarEliminacion(): Promise<void> {
    const alert = await this.alertCtrl.create({
      header: 'Eliminar mi cuenta',
      message:
        'Esta acción anonimizará tus datos personales y cerrará tu sesión de forma permanente. ¿Deseas continuar?',
      buttons: [
        { text: 'Cancelar', role: 'cancel' },
        { text: 'Sí, eliminar cuenta', role: 'destructive' },
      ],
    });
    await alert.present();
    const { role } = await alert.onDidDismiss();
    if (role !== 'destructive') return;

    this.eliminando.set(true);
    this.legalApi.eliminarMiCuenta().subscribe({
      next: () => {
        this.eliminando.set(false);
        this.auth.logout();
        void this.toast.success('Cuenta eliminada', 'Tus datos personales fueron anonimizados.');
        void this.router.navigateByUrl('/login');
      },
      error: (err) => {
        this.eliminando.set(false);
        void this.toast.error(
          'No pudimos eliminar tu cuenta',
          mensajeErrorAccion(err, {
            409: 'No puedes eliminar tu cuenta mientras tengas órdenes, insumos, liquidaciones o disputas activas.',
          }),
        );
      },
    });
  }
}
