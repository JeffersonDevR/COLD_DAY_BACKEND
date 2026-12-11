import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, finalize, Observable, of, tap } from 'rxjs';
import { AdminApi } from '../../core/service/admin-api';
import { TecnicosApi } from '../../core/service/tecnicos-api';
import { refrescarConActividadAdmin } from '../../core/service/admin-actividad-refresco';
import { SseService, TipoActividadAdmin } from '../../core/service/sse.service';
import { ToastService } from '../../core/alertas/toast.service';
import { avisarErrorAccion } from '../../core/alertas/mensaje-error';
import { DocumentoTecnico, TecnicoResponse } from '../../core/models/common.models';
import { crearExpedientes } from '../../core/service/expedientes';
import { CargaError } from '../../shared/carga-error/carga-error';
import { tienePermiso } from '../../core/permisos';
import { AuthService } from '../../core/service/auth.service';
import { crearAbridorArchivos } from '../../core/ui/abrir-archivo';
import { Dialogo } from '../../shared/dialogo/dialogo';

/** Actividad administrativa que cambia esta bandeja. */
const TIPOS_VALIDACION: readonly TipoActividadAdmin[] = ['TECNICO_VALIDADO', 'TECNICO_VALIDACION_RECHAZADA'];

/**
 * Copy propia de esta pantalla: el 409 de este endpoint es
 * `DocumentacionIncompletaException`, o sea que el expediente del técnico no
 * está vigente. Reintentar no sirve, así que el mensaje debe decir qué hacer.
 */
const MENSAJES_VALIDACION: Record<number, string> = {
  409: 'El expediente del técnico no está completo o tiene documentos vencidos. Pídele que actualice la documentación antes de validarlo.',
  404: 'El técnico ya no está registrado. Actualiza la lista e inténtalo de nuevo.',
};

@Component({
  selector: 'app-validacion-tecnicos-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ReactiveFormsModule, CargaError, Dialogo],
  templateUrl: './validacion-tecnicos-page.html'
})
export class ValidacionTecnicosPage {
  private readonly adminApi = inject(AdminApi);
  private readonly tecnicosApi = inject(TecnicosApi);
  private readonly toast = inject(ToastService);
  private readonly auth = inject(AuthService);
  readonly puedeVerTorre = tienePermiso(this.auth.userRoles(), 'VER_OPERACION');
  /** Canal admin: sin backend real el stream se completa vacío (mock/SSR). */
  private readonly sse = inject(SseService);
  private readonly destruir = inject(DestroyRef);

  /** Abre el archivo de un documento con un enlace temporal (se pide al hacer clic, nunca se guarda). */
  readonly archivos = crearAbridorArchivos((mensaje) => this.toast.error('No se pudo abrir el archivo', mensaje));

  readonly tecnicos = signal<TecnicoResponse[]>([]);
  readonly expedientes = crearExpedientes<DocumentoTecnico>((id) => this.tecnicosApi.getDocumentos(id));
  /** Bandeja de trabajo: un técnico ya aprobado no tiene nada por decidir, así que sale de la lista. */
  readonly pendientes = computed(() => this.tecnicos().filter((t) => t.estadoValidacion !== 'APROBADO'));
  /** Cuentas ya habilitadas: no tienen nada por decidir, pero Recursos Humanos puede consultar sus documentos. */
  readonly aprobados = computed(() => this.tecnicos().filter((t) => t.estadoValidacion === 'APROBADO'));
  readonly vista = signal<'PENDIENTES' | 'APROBADOS'>('PENDIENTES');
  readonly visibles = computed(() => (this.vista() === 'PENDIENTES' ? this.pendientes() : this.aprobados()));
  readonly tecnicoARechazar = signal<TecnicoResponse | null>(null);
  readonly motivoCtrl = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.minLength(5)] });

  /** Carga silenciosa: si falla, la pantalla lo dice y ofrece reintentar. */
  readonly cargando = signal<boolean>(false);
  readonly errorCarga = signal<boolean>(false);

  constructor() {
    this.cargarTecnicos();
    // Solo las validaciones de técnicos mueven esta bandeja.
    refrescarConActividadAdmin({
      sse: this.sse,
      destruir: this.destruir,
      tipos: TIPOS_VALIDACION,
      recargar: () => this.recargarTecnicos(),
    });
  }

  cargarTecnicos(): void {
    this.recargarTecnicos().subscribe();
  }

  /** Carga los expedientes y expone su final para no solapar dos recargas. */
  private recargarTecnicos(): Observable<unknown> {
    this.cargando.set(true);
    this.errorCarga.set(false);
    return this.tecnicosApi.getTecnicos().pipe(
      tap((tecnicos) => {
        this.tecnicos.set(tecnicos);
        this.pendientes().forEach((t) => this.expedientes.cargar(t.id));
      }),
      catchError(() => {
        this.tecnicos.set([]);
        this.errorCarga.set(true);
        return of(null);
      }),
      finalize(() => this.cargando.set(false)),
    );
  }

  /** Los expedientes de los aprobados se piden al abrir esa vista, no antes. */
  cambiarVista(vista: 'PENDIENTES' | 'APROBADOS'): void {
    this.vista.set(vista);
    if (vista === 'APROBADOS') {
      this.aprobados().forEach((t) => this.expedientes.cargar(t.id));
    }
  }

  verArchivo(tec: TecnicoResponse, doc: DocumentoTecnico): void {
    this.archivos.abrir(`doc-${doc.id}`, () => this.tecnicosApi.getArchivoDocumento(tec.id, doc.id));
  }

  aprobar(tec: TecnicoResponse): void {
    this.adminApi.validarDocumentacionTecnico(tec.id, 'APROBADO').subscribe({
      next: () => {
        this.toast.success('Técnico Aprobado', `${tec.nombreCompleto} ha sido habilitado para tomar servicios en Cúcuta.`);
        this.cargarTecnicos();
      },
      // Sin recargar: la fila sigue en pantalla y el admin ve por qué no se habilitó.
      error: (err) => {
        avisarErrorAccion(this.toast, 'No se pudo habilitar al técnico', err, MENSAJES_VALIDACION);
      }
    });
  }

  abrirModalRechazo(tec: TecnicoResponse): void {
    this.tecnicoARechazar.set(tec);
  }

  confirmarRechazo(): void {
    const tec = this.tecnicoARechazar();
    if (!tec || this.motivoCtrl.invalid) return;

    this.adminApi.validarDocumentacionTecnico(tec.id, 'RECHAZADO', this.motivoCtrl.value).subscribe({
      next: () => {
        this.toast.warning('Técnico Rechazado', `Se notificó el motivo a ${tec.nombreCompleto}.`);
        this.tecnicoARechazar.set(null);
        this.motivoCtrl.reset();
        this.cargarTecnicos();
      },
      // El modal queda abierto y el motivo escrito intacto para que el admin reintente.
      error: (err) => {
        avisarErrorAccion(this.toast, 'No se pudo rechazar la validación', err, MENSAJES_VALIDACION);
      }
    });
  }
}
