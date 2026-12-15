import { inject } from '@angular/core';
import { AlertController } from '@ionic/angular';
import { catchError, from, map, of, switchMap } from 'rxjs';
import { LegalApi } from '@core/service/legal-api';
import { LegalConsentGateService } from '@core/service/legal-consent-gate.service';

/**
 * Registra el diálogo bloqueante de Ionic para respuestas HTTP 428 / CONSENTIMIENTO_REQUERIDO.
 */
export function registrarManejadorConsentimientoLegal(): void {
  const gate = inject(LegalConsentGateService);
  const legalApi = inject(LegalApi);
  const alertCtrl = inject(AlertController);

  gate.registrarManejador(() =>
    legalApi.consultarEstadoConsentimiento().pipe(
      switchMap((estado) => {
        if (estado.alDia || estado.documentosPendientes.length === 0) {
          return of(true);
        }
        const titulos = estado.documentosPendientes
          .map((d) => `• ${d.titulo} (v${d.version})`)
          .join('\n');

        return from(
          alertCtrl.create({
            header: 'Actualización de términos legales',
            message: `Debes aceptar la versión vigente para continuar:\n${titulos}`,
            backdropDismiss: false,
            buttons: [
              { text: 'Cancelar', role: 'cancel' },
              { text: 'Aceptar y continuar', role: 'confirm' },
            ],
          }),
        ).pipe(
          switchMap((alert) => from(alert.present()).pipe(switchMap(() => from(alert.onDidDismiss())))),
          switchMap((res) => {
            if (res.role !== 'confirm') {
              return of(false);
            }
            const items = estado.documentosPendientes.map((d) => ({
              documentoLegalId: d.id,
              aceptado: true,
            }));
            return legalApi.registrarConsentimientos(items).pipe(map(() => true));
          }),
        );
      }),
      catchError(() => of(false)),
    ),
  );
}
