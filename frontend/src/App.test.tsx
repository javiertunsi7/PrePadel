import { act, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { fakeApi, registeredStore, renderApp } from './test/fixtures';

describe('aviso del partido con la app abierta', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('salta también si a esa hora el jugador está haciendo una rutina', async () => {
    const shown: string[] = [];
    vi.stubGlobal(
      'Notification',
      Object.assign(
        function (this: unknown, title: string) {
          shown.push(title);
        },
        { permission: 'granted' },
      ),
    );
    const store = await registeredStore(fakeApi());
    vi.useFakeTimers();
    // El partido empieza dentro de 30 minutos y 1 segundo: el aviso toca dentro de un segundo.
    store.addMatch(new Date(Date.now() + 30 * 60_000 + 1_000).toISOString());
    renderApp(<App />, store, '/rutina/calentamiento-prepartido');
    expect(screen.getByRole('heading', { name: 'Calentamiento prepartido' })).toBeInTheDocument();

    await act(async () => {
      await vi.advanceTimersByTimeAsync(1_500);
    });

    expect(shown).toEqual(['Toca calentar']);
  });
});
