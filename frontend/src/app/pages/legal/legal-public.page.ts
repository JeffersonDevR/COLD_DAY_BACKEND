import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { DocumentoLegalDto, LegalApi } from '../../core/service/legal-api';

type SeccionLegal = 'terminos' | 'privacidad' | 'eliminacion-datos';

@Component({
  selector: 'app-legal-public-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  template: `
    <main class="mx-auto max-w-3xl px-6 py-10 text-slate-200">
      <header class="mb-8 flex items-center justify-between border-b border-slate-800 pb-4">
        <h1 class="text-2xl font-bold text-slate-50">{{ titulo() }}</h1>
        <a routerLink="/login" class="text-sm text-cyan-400 hover:underline">Volver al ingreso</a>
      </header>

      @if (seccion() === 'eliminacion-datos') {
        <section class="space-y-4 rounded-xl border border-slate-800 bg-slate-900 p-6">
          <h2 class="text-lg font-semibold text-slate-50">Derecho de supresión y eliminación de cuenta</h2>
          <p class="text-slate-300">
            En cumplimiento de la Ley 1581 de 2012 (Habeas Data) y las políticas de Google Play y App Store,
            puedes solicitar la eliminación y anonimización de tus datos personales en cualquier momento.
          </p>
          <ol class="list-decimal space-y-2 pl-5 text-slate-300">
            <li>Abre la app móvil COLD DAY e inicia sesión con tu cuenta.</li>
            <li>Ingresa a <strong>Mi cuenta → Privacidad y datos</strong>.</li>
            <li>Selecciona <strong>Eliminar mi cuenta y datos personales</strong> y confirma tu solicitud.</li>
          </ol>
          <p class="text-sm text-slate-400">
            Nota: No podrás eliminar tu cuenta mientras tengas órdenes de trabajo, requerimientos de insumos,
            liquidaciones o disputas activas. Los registros contables y tributarios históricos se conservan
            anonimizados conforme a la normativa colombiana.
          </p>
          <p class="pt-2">
            <a routerLink="/legal/pqrs" class="text-cyan-400 hover:underline">
              ¿Necesitas radicar una solicitud de Habeas Data o PQRS? Hazlo aquí
            </a>
          </p>
        </section>
      } @else {
        <section class="space-y-4 rounded-xl border border-slate-800 bg-slate-900 p-6">
          <p class="text-slate-300">
            Documentos legales vigentes de COLD DAY (Colombia — Ley 1581 de 2012 y Ley 1480 de 2011).
          </p>
          @if (documentos().length > 0) {
            <ul class="space-y-3">
              @for (doc of documentos(); track doc.id) {
                <li class="flex items-center justify-between rounded-lg border border-slate-800 p-4">
                  <div>
                    <p class="font-medium text-slate-100">{{ doc.titulo }}</p>
                    <p class="text-xs text-slate-400">Versión {{ doc.version }} · Vigente desde {{ doc.vigenteDesde }}</p>
                  </div>
                  <a
                    [href]="doc.urlPublica"
                    target="_blank"
                    rel="noopener"
                    class="text-sm text-cyan-400 hover:underline"
                  >
                    Abrir documento
                  </a>
                </li>
              }
            </ul>
          } @else {
            <p class="text-sm text-slate-400">
              Consulta nuestras políticas vigentes o radica una consulta en
              <a routerLink="/legal/pqrs" class="text-cyan-400 hover:underline">/legal/pqrs</a>.
            </p>
          }
        </section>
      }
    </main>
  `,
})
export class LegalPublicPage {
  private readonly route = inject(ActivatedRoute);
  private readonly legalApi = inject(LegalApi);

  protected readonly seccion = signal<SeccionLegal>('terminos');
  protected readonly titulo = signal('Términos y Condiciones');
  protected readonly documentos = signal<readonly DocumentoLegalDto[]>([]);

  constructor() {
    const data = this.route.snapshot.data as { seccion?: SeccionLegal };
    const sec: SeccionLegal = data.seccion ?? 'terminos';
    this.seccion.set(sec);
    if (sec === 'privacidad') {
      this.titulo.set('Política de Tratamiento de Datos Personales');
    } else if (sec === 'eliminacion-datos') {
      this.titulo.set('Eliminación de Cuenta y Datos Personales');
    } else {
      this.titulo.set('Términos y Condiciones');
    }

    if (sec !== 'eliminacion-datos') {
      this.legalApi
        .obtenerDocumentosVigentes('CLIENTE')
        .pipe(catchError(() => of([] as readonly DocumentoLegalDto[])))
        .subscribe((docs) => this.documentos.set(docs));
    }
  }
}
