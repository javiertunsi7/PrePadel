import { describe, expect, it } from 'vitest';
import { content, playerState } from '../test/fixtures';
import { applyOptimistic, toRequest, type Mutation } from './sync';
import type { Enrollment } from './types';

// El programa de prueba tiene 2 semanas de 3 sesiones.
function enrollment(overrides: Partial<Enrollment> = {}): Enrollment {
  return {
    programSlug: 'codo-de-padel',
    currentWeek: 1,
    totalWeeks: 2,
    sessionsDoneThisWeek: 0,
    sessionsPerWeek: 3,
    routineSlug: 'codo-semana-1',
    completed: false,
    startedAt: '2026-11-01T10:00:00Z',
    ...overrides,
  };
}

function completion(routineSlug: string, id = 'c-1'): Mutation {
  return { kind: 'completion', id, routineSlug, completedAt: '2026-11-10T18:00:00Z' };
}

function pain(zone: string, score: number): Mutation {
  return { kind: 'pain', id: 'p-1', zone, score, context: 'CHECK_IN', recordedAt: '2026-11-10T20:00:00Z' };
}

describe('rutinas terminadas, aplicadas en local', () => {
  it('una sesión del programa suma en la semana en curso', () => {
    const next = applyOptimistic(playerState({ enrollment: enrollment() }), completion('codo-semana-1'), content);

    expect(next.recentCompletions[0]).toMatchObject({ id: 'c-1', routineSlug: 'codo-semana-1' });
    expect(next.enrollment).toMatchObject({ currentWeek: 1, sessionsDoneThisWeek: 1 });
  });

  it('la tercera sesión abre la semana siguiente con su rutina', () => {
    const state = playerState({ enrollment: enrollment({ sessionsDoneThisWeek: 2 }) });

    expect(applyOptimistic(state, completion('codo-semana-1'), content).enrollment).toMatchObject({
      currentWeek: 2,
      sessionsDoneThisWeek: 0,
      routineSlug: 'codo-semana-2',
      completed: false,
    });
  });

  it('la última sesión de la última semana completa el programa', () => {
    const state = playerState({
      enrollment: enrollment({ currentWeek: 2, sessionsDoneThisWeek: 2, routineSlug: 'codo-semana-2' }),
    });

    expect(applyOptimistic(state, completion('codo-semana-2'), content).enrollment).toMatchObject({
      currentWeek: 2,
      completed: true,
    });
  });

  it('el calentamiento se guarda pero no cuenta como sesión del programa', () => {
    const state = playerState({ enrollment: enrollment({ sessionsDoneThisWeek: 1 }) });
    const next = applyOptimistic(state, completion('calentamiento-prepartido'), content);

    expect(next.recentCompletions).toHaveLength(1);
    expect(next.enrollment?.sessionsDoneThisWeek).toBe(1);
  });

  it('con «para y consulta» en la zona, la sesión hecha igualmente se guarda pero el programa no avanza', () => {
    const stop = { zone: 'ELBOW', kind: 'HIGH_PAIN' as const, message: 'Codo: dolor de 8/10.' };
    const state = playerState({ enrollment: enrollment({ sessionsDoneThisWeek: 2 }), alerts: [stop] });
    const next = applyOptimistic(state, completion('codo-semana-1'), content);

    expect(next.recentCompletions).toHaveLength(1);
    expect(next.enrollment).toEqual(state.enrollment);
    // Registrar dolor bajo quita la pausa: la siguiente sesión ya cuenta.
    const resumed = applyOptimistic(applyOptimistic(next, pain('ELBOW', 3), content), completion('codo-semana-1', 'c-2'), content);
    expect(resumed.enrollment).toMatchObject({ currentWeek: 2, sessionsDoneThisWeek: 0 });
  });

  it('aplicar dos veces la misma acción no la duplica', () => {
    const once = applyOptimistic(playerState({ enrollment: enrollment() }), completion('codo-semana-1'), content);

    expect(applyOptimistic(once, completion('codo-semana-1'), content)).toBe(once);
  });
});

describe('dolor y programas, aplicados en local', () => {
  it('el dolor registrado pasa a ser el último de su zona', () => {
    const next = applyOptimistic(
      playerState(),
      { kind: 'pain', id: 'p-1', zone: 'KNEE', score: 4, context: 'POST_MATCH', recordedAt: '2026-11-10T20:00:00Z' },
      content,
    );

    expect(next.pain[0]).toMatchObject({ zone: 'KNEE', score: 4 });
    expect(next.risk.find((risk) => risk.zone === 'KNEE')?.lastPain).toBe(4);
    expect(next.risk.find((risk) => risk.zone === 'ELBOW')?.lastPain).toBe(6);
  });

  it('un dolor que llega al umbral pide parar y consultar sin esperar al servidor', () => {
    const state = playerState({
      alerts: [{ zone: 'ELBOW', kind: 'PERSISTENT_PAIN', message: 'Codo: llevas días con molestias.' }],
    });

    const next = applyOptimistic(state, pain('ELBOW', 7), content);

    expect(next.alerts).toEqual([
      {
        zone: 'ELBOW',
        kind: 'HIGH_PAIN',
        message: 'Codo: dolor de 7/10. Para el programa y consulta con un fisioterapeuta o médico antes de seguir.',
      },
    ]);
  });

  it('un dolor por debajo del umbral quita ese aviso y deja los demás al servidor', () => {
    const lingering = { zone: 'KNEE', kind: 'PERSISTENT_PAIN', message: 'Rodilla: llevas días con molestias.' } as const;
    const state = playerState({
      alerts: [{ zone: 'ELBOW', kind: 'HIGH_PAIN', message: 'Codo: dolor de 8/10.' }, lingering],
    });

    expect(applyOptimistic(state, pain('ELBOW', 6), content).alerts).toEqual([lingering]);
  });

  it('empezar un programa coloca al jugador en la primera sesión de la semana 1, a la hora del móvil', () => {
    const next = applyOptimistic(
      playerState(),
      { kind: 'enroll', id: 'e-1', programSlug: 'codo-de-padel', startedAt: '2026-11-20T09:30:00.000Z' },
      content,
    );

    expect(next.enrollment).toMatchObject({
      programSlug: 'codo-de-padel',
      currentWeek: 1,
      totalWeeks: 2,
      sessionsDoneThisWeek: 0,
      sessionsPerWeek: 3,
      routineSlug: 'codo-semana-1',
      startedAt: '2026-11-20T09:30:00.000Z',
    });
  });

  it('volver a empezar el programa en curso no pierde el progreso', () => {
    const state = playerState({ enrollment: enrollment({ currentWeek: 2, sessionsDoneThisWeek: 1 }) });

    expect(applyOptimistic(state, { kind: 'enroll', id: 'e-1', programSlug: 'codo-de-padel' }, content)).toBe(state);
  });

  it('un programa completado sí se puede repetir desde el principio', () => {
    const state = playerState({ enrollment: enrollment({ currentWeek: 2, completed: true }) });
    const next = applyOptimistic(state, { kind: 'enroll', id: 'e-1', programSlug: 'codo-de-padel' }, content);

    expect(next.enrollment).toMatchObject({ currentWeek: 1, completed: false });
  });
});

describe('peticiones al servidor', () => {
  const target = { endpoint: 'https://fcm.googleapis.com/fcm/send/abc', p256dh: 'clave', auth: 'secreto' };

  it('cada acción va a su ruta con el id generado en el móvil', () => {
    expect(toRequest(completion('codo-semana-1', 'abc'))).toEqual({
      method: 'POST',
      path: '/me/completions',
      body: { id: 'abc', routineSlug: 'codo-semana-1', completedAt: '2026-11-10T18:00:00Z' },
    });
    // El alta lleva su id (reenviarla no la repite) y la hora en que el jugador se apuntó.
    expect(
      toRequest({ kind: 'enroll', id: 'e-1', programSlug: 'codo-de-padel', startedAt: '2026-11-20T09:30:00.000Z' }),
    ).toEqual({
      method: 'POST',
      path: '/me/enrollment',
      body: { id: 'e-1', programSlug: 'codo-de-padel', startedAt: '2026-11-20T09:30:00.000Z' },
    });
    // Las de colas guardadas antes no tienen hora: el servidor pone la suya.
    expect(toRequest({ kind: 'enroll', id: 'e-2', programSlug: 'codo-de-padel' })).toMatchObject({
      body: { id: 'e-2', programSlug: 'codo-de-padel', startedAt: null },
    });
  });

  it('cada partido va con su id, y quitar uno es borrar ese', () => {
    const match: Mutation = {
      kind: 'match',
      id: 'm-1',
      matchId: 'partido-martes',
      matchAt: '2026-11-17T18:00:00.000Z',
      weekly: true,
      timeZone: 'Europe/Madrid',
      subscription: target,
    };
    expect(toRequest(match)).toEqual({
      method: 'POST',
      path: '/me/matches',
      body: {
        id: 'partido-martes',
        matchAt: '2026-11-17T18:00:00.000Z',
        weekly: true,
        timeZone: 'Europe/Madrid',
        subscription: target,
      },
    });
    expect(toRequest({ kind: 'match-removal', id: 'm-2', matchId: 'partido-martes' })).toEqual({
      method: 'DELETE',
      path: '/me/matches/partido-martes',
    });
    expect(applyOptimistic(playerState(), match, content)).toEqual(playerState());
  });

  it('lo que quedó en cola con el formato de un solo partido sigue yendo a su ruta de siempre', () => {
    // Guardado antes del partido semanal: sin weekly ni timeZone.
    const old = { kind: 'reminder', id: 'r-1', matchAt: '2026-11-12T19:00:00.000Z', subscription: target } as Mutation;

    expect(toRequest(old)).toEqual({
      method: 'POST',
      path: '/me/reminder',
      body: { matchAt: '2026-11-12T19:00:00.000Z', subscription: target, weekly: false, timeZone: null },
    });
  });
});
