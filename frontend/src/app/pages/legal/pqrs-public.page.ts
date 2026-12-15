import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { PqrsApi, SolicitudPqrsDto, TipoPqrs } from '../../core/service/pqrs-api';

@Component({
  selector: 'app-pqrs-public-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <main class="mx-auto max-w-3xl space-y-8 px-6 py-10 text-slate-200">
      <header class="flex items-center justify-between border-b border-slate-800 pb-4">
        <h1 class="text-2xl font-bold text-slate-50">Radicación y Consulta de PQRS</h1>
        <a routerLink="/login" class="text-sm text-cyan-400 hover:underline">Volver al ingreso</a>
      </header>

      <section class="rounded-xl border border-slate-800 bg-slate-900 p-6">
        <h2 class="mb-4 text-lg font-semibold text-slate-50">Radicar nueva solicitud</h2>
        <form [formGroup]="radicarForm" (ngSubmit)="radicar()" class="space-y-4">
          <div>
            <label for="pqrs-tipo" class="mb-1 block text-sm text-slate-300">Tipo de solicitud</label>
            <select
              id="pqrs-tipo"
              formControlName="tipo"
              class="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100"
            >
              <option value="PETICION">Petición</option>
              <option value="QUEJA">Queja</option>
              <option value="RECLAMO">Reclamo</option>
              <option value="SUGERENCIA">Sugerencia</option>
            </select>
          </div>

          <div>
            <label for="pqrs-desc" class="mb-1 block text-sm text-slate-300">Descripción</label>
            <textarea
              id="pqrs-desc"
              formControlName="descripcion"
              rows="4"
              placeholder="Describe tu petición, queja, reclamo o sugerencia..."
              class="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100"
            ></textarea>
          </div>

          @if (errorRadicar(); as err) {
            <p class="text-sm text-red-400" role="alert">{{ err }}</p>
          }

          @if (radicada(); as res) {
            <div class="rounded-lg border border-emerald-700 bg-emerald-950 p-4 text-sm text-emerald-200">
              <p><strong>Radicado:</strong> {{ res.numeroRadicado }}</p>
              <p><strong>Estado:</strong> {{ res.estado }}</p>
              <p><strong>Fecha límite de respuesta (15 días hábiles):</strong> {{ res.fechaLimiteRespuestaUtc }}</p>
            </div>
          }

          <button
            type="submit"
            [disabled]="enviando() || radicarForm.invalid"
            class="rounded-lg bg-cyan-500 px-5 py-2.5 font-semibold text-slate-950 disabled:opacity-50"
          >
            {{ enviando() ? 'Radicando...' : 'Radicar PQRS' }}
          </button>
        </form>
      </section>

      <section class="rounded-xl border border-slate-800 bg-slate-900 p-6">
        <h2 class="mb-4 text-lg font-semibold text-slate-50">Consultar estado por radicado</h2>
        <form [formGroup]="consultaForm" (ngSubmit)="consultar()" class="flex gap-3">
          <input
            type="text"
            formControlName="radicado"
            placeholder="Ej. PQRS-2026-000001"
            class="flex-1 rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100"
          />
          <button
            type="submit"
            [disabled]="consultando() || consultaForm.invalid"
            class="rounded-lg border border-cyan-500 px-4 py-2 font-semibold text-cyan-400 disabled:opacity-50"
          >
            Consultar
          </button>
        </form>

        @if (errorConsulta(); as err) {
          <p class="mt-3 text-sm text-red-400" role="alert">{{ err }}</p>
        }

        @if (consultada(); as item) {
          <div class="mt-4 rounded-lg border border-slate-700 bg-slate-950 p-4 text-sm">
            <p><strong>Radicado:</strong> {{ item.numeroRadicado }}</p>
            <p><strong>Tipo:</strong> {{ item.tipo }} · <strong>Estado:</strong> {{ item.estado }}</p>
            <p class="mt-1 text-slate-300">{{ item.descripcion }}</p>
            <p class="mt-2 text-xs text-slate-400">
              Fecha límite de respuesta: {{ item.fechaLimiteRespuestaUtc }}
            </p>
          </div>
        }
      </section>
    </main>
  `,
})
export class PqrsPublicPage {
  private readonly pqrsApi = inject(PqrsApi);

  protected readonly enviando = signal(false);
  protected readonly consultando = signal(false);
  protected readonly errorRadicar = signal<string | null>(null);
  protected readonly errorConsulta = signal<string | null>(null);
  protected readonly radicada = signal<SolicitudPqrsDto | null>(null);
  protected readonly consultada = signal<SolicitudPqrsDto | null>(null);

  protected readonly radicarForm = new FormGroup({
    tipo: new FormControl<TipoPqrs>('PETICION', { nonNullable: true, validators: [Validators.required] }),
    descripcion: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(10), Validators.maxLength(4000)],
    }),
  });

  protected readonly consultaForm = new FormGroup({
    radicado: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  protected radicar(): void {
    if (this.radicarForm.invalid || this.enviando()) return;
    this.enviando.set(true);
    this.errorRadicar.set(null);
    const { tipo, descripcion } = this.radicarForm.getRawValue();
    this.pqrsApi.radicar({ tipo, descripcion }).subscribe({
      next: (res) => {
        this.radicada.set(res);
        this.enviando.set(false);
        this.radicarForm.reset({ tipo: 'PETICION', descripcion: '' });
      },
      error: () => {
        this.errorRadicar.set('No pudimos radicar tu solicitud. Intenta de nuevo.');
        this.enviando.set(false);
      },
    });
  }

  protected consultar(): void {
    if (this.consultaForm.invalid || this.consultando()) return;
    this.consultando.set(true);
    this.errorConsulta.set(null);
    this.consultada.set(null);
    this.pqrsApi.consultar(this.consultaForm.controls.radicado.value).subscribe({
      next: (res) => {
        this.consultada.set(res);
        this.consultando.set(false);
      },
      error: () => {
        this.errorConsulta.set('No encontramos una solicitud con ese número de radicado.');
        this.consultando.set(false);
      },
    });
  }
}
