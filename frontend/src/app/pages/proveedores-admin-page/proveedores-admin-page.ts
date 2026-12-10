import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { AdminApi } from '../../core/service/admin-api';
import { ProveedoresApi } from '../../core/service/proveedores-api';
import { ToastService } from '../../core/alertas/toast.service';
import { avisarErrorAccion } from '../../core/alertas/mensaje-error';
import { IncumplimientoInsumo, ProveedorResponse } from '../../core/models/common.models';
import { CargaError } from '../../shared/carga-error/carga-error';
import { DocumentoProveedorApiResponse } from '../../core/models/backend.dto';
import { crearAbridorArchivos } from '../../core/ui/abrir-archivo';
import { AuthService } from '../../core/service/auth.service';
import { crearExpedientes } from '../../core/service/expedientes';
import { Dialogo } from '../../shared/dialogo/dialogo';

/**
 * Copy propia de esta pantalla: el 409 de este endpoint significa que el
 * expediente del proveedor no está completo o tiene documentos vencidos.
 * Reintentar no sirve, así que el mensaje debe decir qué hacer.
 */
const MENSAJES_VALIDACION: Record<number, string> = {
  // El backend responde 400 (DocumentacionProveedorIncompleta): sin documentos o con alguno vencido.
  400: 'El proveedor no tiene documentos cargados o alguno está vencido. Pídele que suba su documentación vigente antes de validarlo.',
  409: 'El expediente del proveedor no está completo o tiene documentos vencidos. Pídele que actualice la documentación antes de validarlo.',
  404: 'El proveedor ya no está registrado. Actualiza la lista e inténtalo de nuevo.',
};

/**
 * Validación documental de proveedores (administrador y Recursos Humanos). El alta ya no
 * vive aquí: los proveedores se auto-registran desde la página pública
 * `/registro`. Esta pantalla solo lista (incluye inactivos, P4) y aprueba o
 * rechaza el expediente de cada proveedor.
 */
@Component({
  selector: 'app-proveedores-admin-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, CargaError, DatePipe, Dialogo],
  templateUrl: './proveedores-admin-page.html'
})
export class ProveedoresAdminPage {
  private readonly adminApi = inject(AdminApi);
  private readonly proveedoresApi = inject(ProveedoresApi);
  private readonly toast = inject(ToastService);
  private readonly auth = inject(AuthService);

  /** El registro de ETA incumplidos es solo del administrador. */
  readonly esAdministrador = this.auth.userRoles().has('ADMINISTRADOR');
  readonly expedientes = crearExpedientes<DocumentoProveedorApiResponse>(
    (id) => this.proveedoresApi.getDocumentos(id),
  );

  /** Abre el archivo de un documento con un enlace temporal (se pide al hacer clic, nunca se guarda). */
  readonly archivos = crearAbridorArchivos((mensaje) => this.toast.error('No se pudo abrir el archivo', mensaje));

  readonly proveedores = signal<ProveedorResponse[]>([]);
  /** Bandeja de trabajo: un proveedor ya aprobado no tiene nada por decidir, así que sale de la lista. */
  readonly pendientes = computed(() => this.proveedores().filter((p) => p.estadoValidacion !== 'APROBADO'));
  /** Cuentas ya habilitadas: no tienen nada por decidir, pero Recursos Humanos puede consultar sus documentos. */
  readonly aprobados = computed(() => this.proveedores().filter((p) => p.estadoValidacion === 'APROBADO'));
  readonly vista = signal<'PENDIENTES' | 'APROBADOS'>('PENDIENTES');
  readonly visibles = computed(() => (this.vista() === 'PENDIENTES' ? this.pendientes() : this.aprobados()));
  readonly proveedorARechazar = signal<ProveedorResponse | null>(null);
  readonly motivoCtrl = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.minLength(5)] });

  /** Carga silenciosa: si falla, la pantalla lo dice y ofrece reintentar. */
  readonly cargando = signal<boolean>(false);
  readonly errorCarga = signal<boolean>(false);

  /** Registro de ETA incumplidos: solo consulta, con su propia carga y error. */
  readonly incumplimientos = signal<IncumplimientoInsumo[]>([]);
  readonly cargandoIncumplimientos = signal(false);
  readonly errorIncumplimientos = signal(false);
  /** El servidor devuelve como máximo esta cantidad. */
  readonly topeIncumplimientos = 200;
  readonly totalesPorProveedor = computed(() => {
    const totales = new Map<string, { proveedorId: string; razonSocial: string; total: number }>();
    for (const { proveedorId, razonSocial } of this.incumplimientos()) {
      const actual = totales.get(proveedorId) ?? { proveedorId, razonSocial, total: 0 };
      totales.set(proveedorId, { ...actual, total: actual.total + 1 });
    }
    return [...totales.values()].sort((a, b) => b.total - a.total);
  });

  constructor() {
    this.cargar();
    if (this.esAdministrador) {
      this.cargarIncumplimientos();
    }
  }

  cargarIncumplimientos(): void {
    this.cargandoIncumplimientos.set(true);
    this.errorIncumplimientos.set(false);
    this.proveedoresApi.getIncumplimientos().subscribe({
      next: (filas) => {
        this.incumplimientos.set(filas);
        this.cargandoIncumplimientos.set(false);
      },
      error: () => {
        this.incumplimientos.set([]);
        this.cargandoIncumplimientos.set(false);
        this.errorIncumplimientos.set(true);
      },
    });
  }

  cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set(false);
    this.adminApi.getProveedores().subscribe({
      next: (proveedores) => {
        this.proveedores.set(proveedores);
        this.cargando.set(false);
        this.pendientes().forEach((p) => this.expedientes.cargar(p.id));
      },
      error: () => {
        this.proveedores.set([]);
        this.cargando.set(false);
        this.errorCarga.set(true);
      },
    });
  }

  /** Los expedientes de los aprobados se piden al abrir esa vista, no antes. */
  cambiarVista(vista: 'PENDIENTES' | 'APROBADOS'): void {
    this.vista.set(vista);
    if (vista === 'APROBADOS') {
      this.aprobados().forEach((p) => this.expedientes.cargar(p.id));
    }
  }

  verArchivo(prov: ProveedorResponse, doc: DocumentoProveedorApiResponse): void {
    this.archivos.abrir(`doc-${doc.id}`, () => this.proveedoresApi.getArchivoDocumento(prov.id, doc.id));
  }

  aprobar(prov: ProveedorResponse): void {
    this.proveedoresApi.validarDocumentacion(prov.id, 'APROBAR').subscribe({
      next: () => {
        this.toast.success('Proveedor aprobado', `${prov.razonSocial} puede operar como proveedor de insumos.`);
        this.cargar();
      },
      // Sin recargar: la fila sigue en pantalla y el admin ve por qué no se aprobó.
      error: (err) => {
        avisarErrorAccion(this.toast, 'No se pudo aprobar al proveedor', err, MENSAJES_VALIDACION);
      }
    });
  }

  abrirModalRechazo(prov: ProveedorResponse): void {
    this.proveedorARechazar.set(prov);
  }

  confirmarRechazo(): void {
    const prov = this.proveedorARechazar();
    if (!prov || this.motivoCtrl.invalid) return;

    this.proveedoresApi.validarDocumentacion(prov.id, 'RECHAZAR', this.motivoCtrl.value).subscribe({
      next: () => {
        this.toast.warning('Proveedor rechazado', `Se notificó el motivo a ${prov.razonSocial}.`);
        this.proveedorARechazar.set(null);
        this.motivoCtrl.reset();
        this.cargar();
      },
      // El modal queda abierto y el motivo escrito intacto para que el admin reintente.
      error: (err) => {
        avisarErrorAccion(this.toast, 'No se pudo rechazar la validación', err, MENSAJES_VALIDACION);
      }
    });
  }
}
