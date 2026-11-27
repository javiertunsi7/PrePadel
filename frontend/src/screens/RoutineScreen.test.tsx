import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import type { AppStore } from '../lib/store';
import type { PainAlert } from '../lib/types';
import { fakeApi, playerState, registeredStore, renderApp, storeWithState } from '../test/fixtures';
import { RoutineScreen } from './RoutineScreen';

const elbowStop: PainAlert = { zone: 'ELBOW', kind: 'HIGH_PAIN', message: 'Codo: dolor de 8/10. Para y consulta.' };
const elbowLingering: PainAlert = {
  zone: 'ELBOW',
  kind: 'PERSISTENT_PAIN',
  message: 'Codo: llevas días con molestias. Consulta.',
};
/** Programa del codo en la semana 1, con una de sus tres sesiones hecha. */
const elbowWeek1 = {
  programSlug: 'codo-de-padel',
  currentWeek: 1,
  totalWeeks: 2,
  sessionsDoneThisWeek: 1,
  sessionsPerWeek: 3,
  routineSlug: 'codo-semana-1',
  completed: false,
  startedAt: '2026-11-01T10:00:00Z',
};

function renderRoutine(store: AppStore, slug: string) {
  return renderApp(
    <Routes>
      <Route path="/rutina/:slug" element={<RoutineScreen />} />
      <Route path="/" element={<p>Pantalla de inicio</p>} />
    </Routes>,
    store,
    `/rutina/${slug}`,
  );
}

describe('pantalla de rutina', () => {
  it('antes de empezar enseña los ejercicios, la duración y el material', async () => {
    renderRoutine(await registeredStore(fakeApi()), 'codo-semana-1');

    expect(screen.getByRole('heading', { name: 'Codo de pádel · Semana 1' })).toBeInTheDocument();
    expect(screen.getByText('Apretón de pelota')).toBeInTheDocument();
    expect(screen.getByText('Movilidad de muñeca')).toBeInTheDocument();
    expect(screen.getByText('2 ejercicios')).toBeInTheDocument();
    expect(screen.getByText(/Pelota de pádel/)).toBeInTheDocument();
  });

  it('cada ejercicio lleva su miniatura, o su número si aún no tiene dibujo', async () => {
    renderRoutine(await registeredStore(fakeApi()), 'codo-semana-1');

    const illustrated = screen.getByRole('button', { name: /Apretón de pelota/ });
    const plain = screen.getByRole('button', { name: /Movilidad de muñeca/ });

    expect(illustrated.querySelector('svg.figure')).toBeInTheDocument();
    expect(plain.querySelector('svg.figure')).not.toBeInTheDocument();
    expect(plain).toHaveTextContent(/^2/);
  });

  it('tocar un ejercicio abre su ficha con el dibujo en movimiento y la explicación', async () => {
    const user = userEvent.setup();
    renderRoutine(await registeredStore(fakeApi()), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: /Apretón de pelota/ }));
    const sheet = screen.getByRole('dialog', { name: 'Apretón de pelota' });

    expect(within(sheet).getByRole('img', { name: 'Ilustración: Apretón de pelota' })).toBeInTheDocument();
    expect(sheet.querySelector('animate')).toBeInTheDocument();
    expect(within(sheet).getByText('Cómo se hace Apretón de pelota.')).toBeInTheDocument();
    expect(within(sheet).getByText('3 apretones por mano')).toBeInTheDocument();
    expect(within(sheet).getByText('Cambia de lado a mitad')).toBeInTheDocument();
    expect(sheet).toHaveTextContent('Necesitas: Pelota de pádel');

    await user.click(within(sheet).getByRole('button', { name: 'Cerrar' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('al empezar muestra la cuenta atrás y el primer ejercicio con su ilustración', async () => {
    const user = userEvent.setup();
    renderRoutine(await registeredStore(fakeApi()), 'calentamiento-prepartido');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));

    expect(screen.getByText('Prepárate')).toBeInTheDocument();
    expect(screen.getByRole('timer')).toHaveTextContent('5');
    expect(screen.getByRole('heading', { name: 'Marcha activa' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Ilustración: Marcha activa' })).toBeInTheDocument();
  });

  it('un ejercicio sin ilustración se reproduce igual, solo con el reloj y el texto', async () => {
    const user = userEvent.setup();
    renderRoutine(await registeredStore(fakeApi()), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    const skip = screen.getByRole('button', { name: 'Saltar al siguiente ejercicio' });
    await user.click(skip);
    expect(screen.getByRole('img', { name: 'Ilustración: Apretón de pelota' })).toBeInTheDocument();

    await user.click(skip);
    expect(screen.getByRole('heading', { name: 'Movilidad de muñeca' })).toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.getByText('Cómo se hace Movilidad de muñeca.')).toBeInTheDocument();
  });

  it('al llegar al final guarda la rutina y pregunta por la zona trabajada', async () => {
    const user = userEvent.setup();
    const api = fakeApi();
    renderRoutine(await registeredStore(api), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    const skip = screen.getByRole('button', { name: 'Saltar al siguiente ejercicio' });
    await user.click(skip); // cuenta atrás -> ejercicio 1
    expect(screen.getByText('Ejercicio 1 de 2')).toBeInTheDocument();
    await user.click(skip); // -> ejercicio 2
    await user.click(skip); // -> final

    expect(await screen.findByRole('heading', { name: '¡Rutina hecha!' })).toBeInTheDocument();
    expect(api.send).toHaveBeenCalledWith(
      'token-de-prueba',
      '/me/completions',
      expect.objectContaining({ routineSlug: 'codo-semana-1' }),
    );

    await user.click(within(screen.getByRole('radiogroup', { name: 'Dolor en Codo' })).getByRole('radio', { name: /^2 de 10/ }));
    expect(api.send).toHaveBeenCalledWith(
      'token-de-prueba',
      '/me/pain',
      expect.objectContaining({ zone: 'ELBOW', score: 2, context: 'CHECK_IN' }),
    );
    expect(screen.getByRole('status')).toHaveTextContent('Guardado: 2/10');
  });

  it('salir a mitad pausa la rutina y pide confirmación', async () => {
    const user = userEvent.setup();
    const api = fakeApi();
    renderRoutine(await registeredStore(api), 'calentamiento-prepartido');
    await user.click(screen.getByRole('button', { name: 'Empezar' }));

    await user.click(screen.getByRole('button', { name: 'Salir de la rutina' }));
    const dialog = screen.getByRole('dialog', { name: 'Salir de la rutina' });
    expect(screen.getByText('En pausa')).toBeInTheDocument();

    await user.click(within(dialog).getByRole('button', { name: 'Seguir con la rutina' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByText('Prepárate')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Salir de la rutina' }));
    await user.click(screen.getByRole('button', { name: 'Salir' }));
    expect(await screen.findByText('Pantalla de inicio')).toBeInTheDocument();
    expect(api.send).not.toHaveBeenCalled();
  });

  it('salir en mitad de un ejercicio anota en cuál se dejó', async () => {
    const user = userEvent.setup();
    const api = fakeApi();
    renderRoutine(await registeredStore(api), 'codo-semana-1');
    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    await user.click(screen.getByRole('button', { name: 'Saltar al siguiente ejercicio' }));

    await user.click(screen.getByRole('button', { name: 'Salir de la rutina' }));
    await user.click(screen.getByRole('button', { name: 'Salir' }));

    expect(await screen.findByText('Pantalla de inicio')).toBeInTheDocument();
    await vi.waitFor(() =>
      expect(api.send).toHaveBeenCalledWith(
        'token-de-prueba',
        '/me/abandonments',
        expect.objectContaining({ routineSlug: 'codo-semana-1', exerciseSlug: expect.any(String) }),
      ),
    );
  });

  it('si el dolor de la zona pide parar, avisa y pide confirmación antes de empezar', async () => {
    const user = userEvent.setup();
    renderRoutine(await storeWithState(playerState({ alerts: [elbowStop] })), 'codo-semana-1');

    expect(screen.getByRole('alert')).toHaveTextContent('Codo: dolor de 8/10');
    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    expect(screen.queryByRole('timer')).not.toBeInTheDocument();
    expect(screen.getByText(/no contará para el programa\. ¿Quieres empezar igualmente\?/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Sí, empezar igualmente' }));
    expect(screen.getByText('Prepárate')).toBeInTheDocument();
    expect(screen.getByRole('timer')).toHaveTextContent('5');
  });

  it('una sesión hecha igualmente con el programa en pausa dice al final que no cuenta', async () => {
    const user = userEvent.setup();
    renderRoutine(await storeWithState(playerState({ enrollment: elbowWeek1, alerts: [elbowStop] })), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    await user.click(screen.getByRole('button', { name: 'Sí, empezar igualmente' }));
    const skip = screen.getByRole('button', { name: 'Saltar al siguiente ejercicio' });
    await user.click(skip); // cuenta atrás -> ejercicio 1
    await user.click(skip); // -> ejercicio 2
    await user.click(skip); // -> final

    expect(await screen.findByRole('heading', { name: '¡Rutina hecha!' })).toBeInTheDocument();
    expect(screen.getByText('Programa en pausa por el dolor: esta sesión no cuenta.')).toBeInTheDocument();
    expect(screen.queryByRole('img', { name: /sesiones esta semana/ })).not.toBeInTheDocument();
  });

  it('una sesión que ha contado sigue contando aunque después se marque un dolor que pide parar', async () => {
    const user = userEvent.setup();
    const before = playerState({ enrollment: elbowWeek1 });
    const counted = { ...elbowWeek1, sessionsDoneThisWeek: 2 };
    // Como el servidor: la sesión cuenta y el 8 que se marca después abre el aviso de para y consulta.
    const api = fakeApi({
      register: vi.fn(async () => ({ token: 'token-de-prueba', state: before })),
      me: vi.fn(async () => before),
      send: vi.fn(async (_token: string, path: string) =>
        playerState({ enrollment: counted, alerts: path === '/me/pain' ? [elbowStop] : [] }),
      ),
    });
    renderRoutine(await registeredStore(api), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    const skip = screen.getByRole('button', { name: 'Saltar al siguiente ejercicio' });
    await user.click(skip); // cuenta atrás -> ejercicio 1
    await user.click(skip); // -> ejercicio 2
    await user.click(skip); // -> final
    expect(await screen.findByRole('img', { name: '2 de 3 sesiones esta semana' })).toBeInTheDocument();

    await user.click(within(screen.getByRole('radiogroup', { name: 'Dolor en Codo' })).getByRole('radio', { name: /^8 de 10/ }));
    await vi.waitFor(() =>
      expect(api.send).toHaveBeenCalledWith('token-de-prueba', '/me/pain', expect.objectContaining({ score: 8 })),
    );

    expect(screen.getByRole('img', { name: '2 de 3 sesiones esta semana' })).toBeInTheDocument();
    expect(screen.queryByText('Programa en pausa por el dolor: esta sesión no cuenta.')).not.toBeInTheDocument();
  });

  it('una sesión hecha con el programa en pausa no pasa a contar si después se marca que el dolor ha bajado', async () => {
    const user = userEvent.setup();
    const paused = playerState({ enrollment: elbowWeek1, alerts: [elbowStop] });
    // Como el servidor: la sesión no cuenta y el 2 que se marca después quita el aviso.
    const api = fakeApi({
      register: vi.fn(async () => ({ token: 'token-de-prueba', state: paused })),
      me: vi.fn(async () => paused),
      send: vi.fn(async (_token: string, path: string) => (path === '/me/pain' ? { ...paused, alerts: [] } : paused)),
    });
    renderRoutine(await registeredStore(api), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    await user.click(screen.getByRole('button', { name: 'Sí, empezar igualmente' }));
    const skip = screen.getByRole('button', { name: 'Saltar al siguiente ejercicio' });
    await user.click(skip); // cuenta atrás -> ejercicio 1
    await user.click(skip); // -> ejercicio 2
    await user.click(skip); // -> final
    expect(await screen.findByText('Programa en pausa por el dolor: esta sesión no cuenta.')).toBeInTheDocument();

    await user.click(within(screen.getByRole('radiogroup', { name: 'Dolor en Codo' })).getByRole('radio', { name: /^2 de 10/ }));
    await vi.waitFor(() =>
      expect(api.send).toHaveBeenCalledWith('token-de-prueba', '/me/pain', expect.objectContaining({ score: 2 })),
    );

    expect(screen.getByText('Programa en pausa por el dolor: esta sesión no cuenta.')).toBeInTheDocument();
    expect(screen.queryByRole('img', { name: /sesiones esta semana/ })).not.toBeInTheDocument();
  });

  it('con ese aviso, decir que no vuelve atrás sin empezar', async () => {
    const user = userEvent.setup();
    renderRoutine(await storeWithState(playerState({ alerts: [elbowStop] })), 'codo-semana-1');

    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    await user.click(screen.getByRole('button', { name: 'No, volver' }));

    expect(await screen.findByText('Pantalla de inicio')).toBeInTheDocument();
  });

  it('al registrar que el dolor ha bajado, se puede empezar sin confirmar', async () => {
    const user = userEvent.setup();
    const paused = playerState({ alerts: [elbowStop] });
    const store = await registeredStore(
      fakeApi({
        register: vi.fn(async () => ({ token: 'token-de-prueba', state: paused })),
        me: vi.fn(async () => paused),
        send: vi.fn(async () => playerState()),
      }),
    );
    renderRoutine(store, 'codo-semana-1');
    expect(screen.getByRole('alert')).toBeInTheDocument();

    await act(async () => store.logPain('ELBOW', 3));

    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    expect(screen.getByText('Prepárate')).toBeInTheDocument();
  });

  it.each([
    ['el calentamiento, que no es de ninguna zona,', 'calentamiento-prepartido', elbowStop],
    ['una rutina con molestias que solo piden consultar', 'codo-semana-1', elbowLingering],
  ])('%s empieza sin pedir confirmación', async (_, slug, alert) => {
    const user = userEvent.setup();
    renderRoutine(await storeWithState(playerState({ alerts: [alert] })), slug);

    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Empezar' }));
    expect(screen.getByText('Prepárate')).toBeInTheDocument();
  });

  it('una rutina que no existe devuelve a inicio', async () => {
    renderRoutine(await registeredStore(fakeApi()), 'no-existe');

    expect(screen.getByText('Pantalla de inicio')).toBeInTheDocument();
  });
});
