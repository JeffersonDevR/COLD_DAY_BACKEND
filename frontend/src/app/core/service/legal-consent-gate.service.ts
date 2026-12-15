import { Injectable } from '@angular/core';
import { Observable, of } from 'rxjs';

export type ConsentPromptHandler = () => Observable<boolean>;

/**
 * Puente entre el interceptor HTTP 428 (en @core) y el modal bloqueante
 * de Ionic en la app móvil, sin acoplar @core a @ionic/angular.
 */
@Injectable({ providedIn: 'root' })
export class LegalConsentGateService {
  private handler: ConsentPromptHandler | null = null;
  private enCurso: Observable<boolean> | null = null;

  registrarManejador(handler: ConsentPromptHandler): void {
    this.handler = handler;
  }

  solicitarAceptacion(): Observable<boolean> {
    if (!this.handler) {
      return of(false);
    }
    if (!this.enCurso) {
      this.enCurso = new Observable<boolean>((subscriber) => {
        const sub = this.handler!().subscribe({
          next: (ok) => {
            this.enCurso = null;
            subscriber.next(ok);
            subscriber.complete();
          },
          error: (err) => {
            this.enCurso = null;
            subscriber.error(err);
          },
        });
        return () => sub.unsubscribe();
      });
    }
    return this.enCurso;
  }
}
