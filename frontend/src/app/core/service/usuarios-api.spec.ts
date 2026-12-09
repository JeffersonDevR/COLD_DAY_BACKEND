import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { UsuariosApi } from './usuarios-api';
import { ApiConfig } from './api.config';
import { MockDbService } from './mock-db.service';
import { UsuarioRequest } from '../models/common.models';

describe('UsuariosApi', () => {
  let api: UsuariosApi;
  let config: ApiConfig;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(UsuariosApi);
    config = TestBed.inject(ApiConfig);
    http = TestBed.inject(HttpTestingController);
    config.setUseMocks(false);
  });

  afterEach(() => http.verify());

  it('login hace POST /api/v1/usuarios/login', async () => {
    const promise = firstValueFrom(api.login('a@x.co', 'secreta'));
    const req = http.expectOne('/api/v1/usuarios/login');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ email: 'a@x.co', password: 'secreta' });
    req.flush({ token: 't', expiracion: 'e', rol: 'CLIENTE', roles: ['CLIENTE', 'TECNICO'] });
    expect(await promise).toEqual({ token: 't', expiracion: 'e', rol: 'CLIENTE', roles: ['CLIENTE', 'TECNICO'] });
  });

  it('registro hace POST /api/v1/usuarios y traduce la respuesta', async () => {
    const request: UsuarioRequest = {
      nombre: 'Ana',
      correo: 'a@x.co',
      password: 'p',
      rol: 'CLIENTE',
      aceptaHabeasData: true,
    };
    const promise = firstValueFrom(api.registro(request));
    const req = http.expectOne('/api/v1/usuarios');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toMatchObject({ name: 'Ana', email: 'a@x.co', acceptsDataPolicy: true });
    req.flush({
      id: 1,
      nombre: 'Ana',
      correo: 'a@x.co',
      telefono: null,
      fotoUrl: null,
      rol: 'CLIENTE',
      fechaRegistro: '2026-01-01T00:00:00',
      habeasDataAceptado: true,
      activo: true,
    });
    const usuario = await promise;
    expect(usuario.id).toBe(1);
    expect(usuario.telefono).toBeUndefined();
  });

  it('solicitarRecuperacion en modo real pide revisar el correo y no devuelve token', async () => {
    const promise = firstValueFrom(api.solicitarRecuperacion('a@x.co'));
    const req = http.expectOne('/api/v1/usuarios/recuperar-contrasena');
    expect(req.request.method).toBe('POST');
    req.flush(null);
    const res = await promise;
    expect(res.mensaje).toContain('Revisa tu correo');
    expect(res.tokenSimulado).toBeUndefined();
  });

  it('resetPassword envía nuevaPassword', async () => {
    const promise = firstValueFrom(api.resetPassword('tok', 'nueva'));
    const req = http.expectOne('/api/v1/usuarios/reset-contrasena');
    expect(req.request.body).toEqual({ token: 'tok', newPassword: 'nueva' });
    req.flush(null);
    expect((await promise).mensaje).toContain('actualizada');
  });

  it('login en modo mock devuelve el usuario existente', async () => {
    config.setUseMocks(true);
    const res = await firstValueFrom(api.login('maria.gomez@gmail.com', 'x'));
    expect(res.token).toContain('mock-jwt-token-3');
    expect(res.rol).toBe('CLIENTE');
  });

  it('login en modo mock propaga el conjunto de roles del perfil', async () => {
    config.setUseMocks(true);
    const res = await firstValueFrom(api.login('sofia.dual@coldday.com.co', 'x'));
    expect(res.rol).toBe('CLIENTE');
    expect([...(res.usuario?.roles ?? [])].sort()).toEqual(['CLIENTE', 'TECNICO']);
  });

  it('login en modo mock rechaza credenciales desconocidas', async () => {
    config.setUseMocks(true);
    await expect(firstValueFrom(api.login('nadie@x.co', 'x'))).rejects.toThrow('Credenciales inválidas');
  });

  it('registro en modo mock agrega el usuario', async () => {
    config.setUseMocks(true);
    const mockDb = TestBed.inject(MockDbService);
    const antes = mockDb.usuarios().length;
    const usuario = await firstValueFrom(
      api.registro({ nombre: 'Nuevo', correo: 'nuevo@x.co', password: 'p', rol: 'CLIENTE', aceptaHabeasData: true }),
    );
    expect(usuario.correo).toBe('nuevo@x.co');
    expect(mockDb.usuarios().length).toBe(antes + 1);
  });

  it('recuperación y reset en modo mock responden mensajes', async () => {
    config.setUseMocks(true);
    const recuperacion = await firstValueFrom(api.solicitarRecuperacion('a@x.co'));
    expect(recuperacion.tokenSimulado).toContain('CD-RESET-');
    const reset = await firstValueFrom(api.resetPassword('tok', 'nueva'));
    expect(reset.mensaje).toContain('actualizada');
  });
});
