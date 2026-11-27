import { describe, expect, it, vi } from 'vitest';
// public/push-sw.js no es un módulo: lo carga el service worker. Aquí se ejecuta con un `self` de mentira.
import serviceWorker from '../../public/push-sw.js?raw';

/** Dirección que abriría el aviso del partido al pulsarlo. */
function urlOpenedBy(payload: unknown): string {
  const handlers = new Map<string, (event: unknown) => void>();
  const showNotification = vi.fn((_title: string, _options: NotificationOptions) => Promise.resolve());
  const fakeSelf = {
    location: { origin: 'https://prepadel.example' },
    registration: { showNotification },
    addEventListener: (type: string, handler: (event: unknown) => void) => handlers.set(type, handler),
  };
  new Function('self', serviceWorker)(fakeSelf);

  handlers.get('push')!({ data: { json: () => payload }, waitUntil: () => undefined });

  return showNotification.mock.calls[0][1].data.url;
}

describe('aviso del partido con la app cerrada', () => {
  it('abre la pantalla de la app que trae el aviso', () => {
    expect(urlOpenedBy({ title: 'Toca calentar', url: '/' })).toBe('/');
    expect(urlOpenedBy({ url: '/programas/codo?semana=2' })).toBe('/programas/codo?semana=2');
  });

  it('nunca lleva a otra web, aunque la dirección empiece por «/»', () => {
    expect(urlOpenedBy({ url: '//otra-web.example/entra' })).toBe('/');
    expect(urlOpenedBy({ url: '/\\otra-web.example' })).toBe('/');
    expect(urlOpenedBy({ url: 'https://otra-web.example' })).toBe('/');
    expect(urlOpenedBy({ url: 42 })).toBe('/');
    expect(urlOpenedBy({})).toBe('/');
  });
});
