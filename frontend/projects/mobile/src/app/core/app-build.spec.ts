import { extraerBuild } from './app-build';

describe('extraerBuild', () => {
  it('toma el versionCode de "1.2 (3)"', () => {
    expect(extraerBuild('1.2 (3)')).toBe('3');
  });
  it('devuelve null en el navegador o con formato inesperado', () => {
    expect(extraerBuild(null)).toBeNull();
    expect(extraerBuild('1.2')).toBeNull();
  });
});
