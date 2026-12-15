import { Injectable, inject } from '@angular/core';
import { AlertController } from '@ionic/angular';

const STORAGE_KEY = 'cd_gps_disclosure_ok';

const MENSAJE_DIVULGACION =
  'COLD DAY recopila datos de ubicación incluso cuando la aplicación está cerrada o no está en uso para permitir el seguimiento en tiempo real de tu desplazamiento hacia el domicilio del cliente y asignar órdenes cercanas';

/**
 * Divulgación destacada (Prominent Disclosure) exigida por Google Play
 * antes de solicitar permisos nativos de ubicación en segundo plano.
 */
@Injectable({ providedIn: 'root' })
export class GpsDisclosureService {
  private readonly alertCtrl = inject(AlertController);

  yaAceptado(): boolean {
    try {
      return localStorage.getItem(STORAGE_KEY) === '1';
    } catch {
      return false;
    }
  }

  async solicitarSiHaceFalta(): Promise<boolean> {
    if (this.yaAceptado()) {
      return true;
    }
    const alert = await this.alertCtrl.create({
      header: 'Uso de ubicación en segundo plano',
      message: MENSAJE_DIVULGACION,
      backdropDismiss: false,
      buttons: [
        { text: 'Ahora no', role: 'cancel' },
        { text: 'Continuar', role: 'confirm' },
      ],
    });
    await alert.present();
    const { role } = await alert.onDidDismiss();
    const aceptado = role === 'confirm';
    if (aceptado) {
      try {
        localStorage.setItem(STORAGE_KEY, '1');
      } catch {
        // Storage no disponible en algunos WebViews restringidos.
      }
    }
    return aceptado;
  }
}
