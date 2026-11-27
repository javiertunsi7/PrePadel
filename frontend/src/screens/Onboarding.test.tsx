import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { NetworkError, TooManyRequestsError } from '../lib/api';
import { AppStore } from '../lib/store';
import { fakeApi, registeredStore, renderApp } from '../test/fixtures';
import { Onboarding } from './Onboarding';

function renderOnboarding(store: AppStore) {
  return renderApp(
    <Routes>
      <Route path="/bienvenida" element={<Onboarding />} />
      <Route path="/" element={<p>Pantalla de inicio</p>} />
    </Routes>,
    store,
    '/bienvenida',
  );
}

/** Rellena el cuestionario hasta dejarlo en el paso de consentimiento. */
async function answerQuestions(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole('button', { name: /Empezar/ }));

  await user.type(screen.getByLabelText('¿Cuántos años tienes?'), '47');
  await user.click(screen.getByRole('button', { name: 'Una hora más' }));
  await user.click(screen.getByRole('button', { name: 'Intermedio' }));
  await user.click(screen.getByRole('button', { name: 'Siguiente' }));

  const elbow = await screen.findByRole('radiogroup', { name: 'Molestia en Codo' });
  await user.click(within(elbow).getByRole('radio', { name: /^6 de 10/ }));
  await user.click(screen.getByRole('button', { name: 'Siguiente' }));
}

describe('cuestionario inicial', () => {
  it('lleva de las preguntas al perfil de riesgo y al programa recomendado', async () => {
    const user = userEvent.setup();
    const api = fakeApi();
    renderOnboarding(new AppStore(api));

    await answerQuestions(user);
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'Crear mi plan' }));

    expect(await screen.findByRole('heading', { name: 'Tu punto de partida' })).toBeInTheDocument();
    expect(api.register).toHaveBeenCalledExactlyOnceWith({
      age: 47,
      weeklyHours: 4,
      level: 'INTERMEDIATE',
      discomfort: { ELBOW: 6, KNEE: 0 },
      healthDataConsent: true,
    });
    expect(screen.getByText('Riesgo alto')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Codo de pádel' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Empezar este programa' }));

    expect(await screen.findByText('Pantalla de inicio')).toBeInTheDocument();
    expect(api.send).toHaveBeenCalledWith('token-de-prueba', '/me/enrollment', {
      id: expect.any(String),
      programSlug: 'codo-de-padel',
      startedAt: expect.any(String),
    });
  });

  it('no deja seguir sin edad válida ni nivel', async () => {
    const user = userEvent.setup();
    renderOnboarding(new AppStore(fakeApi()));
    await user.click(screen.getByRole('button', { name: /Empezar/ }));

    const next = screen.getByRole('button', { name: 'Siguiente' });
    expect(next).toBeDisabled();

    await user.type(screen.getByLabelText('¿Cuántos años tienes?'), '12');
    await user.click(screen.getByRole('button', { name: 'Avanzado' }));
    expect(next).toBeDisabled();

    await user.clear(screen.getByLabelText('¿Cuántos años tienes?'));
    await user.type(screen.getByLabelText('¿Cuántos años tienes?'), '52');
    expect(next).toBeEnabled();
  });

  it('no crea el plan sin consentimiento para los datos de salud', async () => {
    const user = userEvent.setup();
    const api = fakeApi();
    renderOnboarding(new AppStore(api));

    await answerQuestions(user);

    expect(screen.getByRole('button', { name: 'Crear mi plan' })).toBeDisabled();
    expect(api.register).not.toHaveBeenCalled();
  });

  it('sin conexión lo explica y deja reintentar', async () => {
    const user = userEvent.setup();
    const register = vi
      .fn(fakeApi().register)
      .mockRejectedValueOnce(new NetworkError());
    renderOnboarding(new AppStore(fakeApi({ register })));

    await answerQuestions(user);
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'Crear mi plan' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('No hay conexión');

    await user.click(screen.getByRole('button', { name: 'Crear mi plan' }));
    expect(await screen.findByRole('heading', { name: 'Tu punto de partida' })).toBeInTheDocument();
  });

  it('si el servidor pide esperar, lo dice en vez de culpar a la conexión', async () => {
    const user = userEvent.setup();
    const register = vi
      .fn(fakeApi().register)
      .mockRejectedValueOnce(new TooManyRequestsError());
    renderOnboarding(new AppStore(fakeApi({ register })));

    await answerQuestions(user);
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'Crear mi plan' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Espera un rato');
    expect(alert).not.toHaveTextContent('No hay conexión');
  });

  it('si llegó con el enlace de un club, lo explica y lo manda con el cuestionario', async () => {
    localStorage.setItem('prepadel.club', JSON.stringify('padel-elche'));
    const user = userEvent.setup();
    const api = fakeApi();
    renderOnboarding(new AppStore(api));

    await answerQuestions(user);
    expect(screen.getByText(/guardamos también de qué club vienes/)).toBeInTheDocument();
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'Crear mi plan' }));

    expect(await screen.findByRole('heading', { name: 'Tu punto de partida' })).toBeInTheDocument();
    expect(api.register).toHaveBeenCalledWith(expect.objectContaining({ club: 'padel-elche' }));
  });

  it('sin enlace de club no menciona ningún club', async () => {
    const user = userEvent.setup();
    renderOnboarding(new AppStore(fakeApi()));

    await answerQuestions(user);

    expect(screen.queryByText(/de qué club vienes/)).not.toBeInTheDocument();
  });

  it('quien ya tiene plan va directo a inicio', async () => {
    renderOnboarding(await registeredStore(fakeApi()));

    expect(screen.getByText('Pantalla de inicio')).toBeInTheDocument();
  });
});
