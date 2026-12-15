import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';
import { guestGuard, recuperarGuard } from './core/guest.guard';
import { roleGuard } from './core/role.guard';
import { rolesCon } from './core/permisos';
import { PanelRedirectComponent } from './core/navihationError/panel-redirect';

export const routes: Routes = [
  // La landing pública vive en un proyecto separado (landing/); la app arranca en login.
  { path: '', pathMatch: 'full', redirectTo: 'login' },
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./pages/login-page/login-page').then(m => m.LoginPage),
    title: 'Ingreso al Sistema - COLD DAY'
  },
  {
    path: 'recuperar',
    canActivate: [recuperarGuard],
    loadComponent: () => import('./pages/recuperar-page/recuperar-page').then(m => m.RecuperarPage),
    title: 'Recuperar Contraseña - COLD DAY'
  },

  // Rutas públicas legales y PQRS (sin autenticación)
  {
    path: 'legal/terminos',
    data: { seccion: 'terminos' },
    loadComponent: () => import('./pages/legal/legal-public.page').then(m => m.LegalPublicPage),
    title: 'Términos y Condiciones - COLD DAY'
  },
  {
    path: 'legal/privacidad',
    data: { seccion: 'privacidad' },
    loadComponent: () => import('./pages/legal/legal-public.page').then(m => m.LegalPublicPage),
    title: 'Política de Privacidad - COLD DAY'
  },
  {
    path: 'legal/eliminacion-datos',
    data: { seccion: 'eliminacion-datos' },
    loadComponent: () => import('./pages/legal/legal-public.page').then(m => m.LegalPublicPage),
    title: 'Eliminación de Datos - COLD DAY'
  },
  {
    path: 'legal/pqrs',
    loadComponent: () => import('./pages/legal/pqrs-public.page').then(m => m.PqrsPublicPage),
    title: 'PQRS - COLD DAY'
  },

  // Redirección inteligente de Panel
  {
    path: 'panel',
    canActivate: [authGuard],
    component: PanelRedirectComponent
  },

  // Cuentas sin rol interno: sus funciones viven en la app móvil.
  {
    path: 'usa-la-app',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/usa-la-app-page/usa-la-app-page').then(m => m.UsaLaAppPage),
    title: 'Usa la app - COLD DAY'
  },

  // Rutas Administrativas y Contables
  {
    path: 'admin/dashboard',
    canActivate: [authGuard, roleGuard(rolesCon('VER_OPERACION'))],
    loadComponent: () => import('./pages/dashboard-admin-page/dashboard-admin-page').then(m => m.DashboardAdminPage),
    title: 'Torre de Control Administrativa - COLD DAY'
  },
  {
    path: 'admin/validacion-tecnicos',
    canActivate: [authGuard, roleGuard(rolesCon('VALIDAR_DOCUMENTACION'))],
    loadComponent: () => import('./pages/validacion-tecnicos-page/validacion-tecnicos-page').then(m => m.ValidacionTecnicosPage),
    title: 'Auditoría de Técnicos - COLD DAY'
  },
  {
    path: 'admin/consignaciones',
    canActivate: [authGuard, roleGuard(rolesCon('GESTIONAR_CONSIGNACIONES'))],
    loadComponent: () => import('./pages/consignaciones-admin-page/consignaciones-admin-page').then(m => m.ConsignacionesAdminPage),
    title: 'Conciliación de Consignaciones - COLD DAY'
  },
  {
    path: 'admin/disputas',
    canActivate: [authGuard, roleGuard(rolesCon('GESTIONAR_DISPUTAS'))],
    loadComponent: () => import('./pages/disputas-admin-page/disputas-admin-page').then(m => m.DisputasAdminPage),
    title: 'Mesa de Mediación - COLD DAY'
  },
  {
    path: 'admin/monitoreo',
    canActivate: [authGuard, roleGuard(rolesCon('VER_OPERACION'))],
    loadComponent: () => import('./pages/monitoreo-ot-page/monitoreo-ot-page').then(m => m.MonitoreoOtPage),
    title: 'Monitoreo Global de OTs - COLD DAY'
  },
  {
    path: 'admin/ot/:id',
    canActivate: [authGuard, roleGuard(rolesCon('VER_OPERACION'))],
    loadComponent: () => import('./pages/admin-ot-detalle-page/admin-ot-detalle-page').then(m => m.AdminOtDetallePage),
    title: 'Detalle de OT - COLD DAY'
  },
  {
    path: 'admin/proveedores',
    canActivate: [authGuard, roleGuard(rolesCon('VALIDAR_DOCUMENTACION'))],
    loadComponent: () => import('./pages/proveedores-admin-page/proveedores-admin-page').then(m => m.ProveedoresAdminPage),
    title: 'Proveedores Auxiliares - COLD DAY'
  },

  {
    path: 'admin/cuentas',
    canActivate: [authGuard, roleGuard(rolesCon('GESTIONAR_CUENTAS'))],
    loadComponent: () => import('./pages/admin-cuentas-page/admin-cuentas-page').then(m => m.AdminCuentasPage),
    title: 'Cuentas - COLD DAY'
  },

  // Fallback
  {
    path: '**',
    redirectTo: 'login'
  }
];
