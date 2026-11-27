import type { RequestBodies } from './api-contract';
import { highPainMessage } from './copy';
import { pausingAlert } from './derive';
import type { Content, Enrollment, PainAlert, PainContext, PlayerState, PushTarget } from './types';

/**
 * Lo que el jugador hace en la app. Cada acción se aplica en local al instante
 * y se guarda en una cola hasta que el servidor la confirma, así la rutina del
 * día funciona sin cobertura. El `id` lo genera el móvil para que reenviar una
 * acción no la duplique en el servidor.
 */
export type Mutation =
  | { kind: 'completion'; id: string; routineSlug: string; completedAt: string }
  | { kind: 'pain'; id: string; zone: string; score: number; context: PainContext; recordedAt: string }
  // `startedAt` falta en las altas guardadas en la cola antes de que existiera.
  | { kind: 'enroll'; id: string; programSlug: string; startedAt?: string }
  // Partido con aviso del servidor (app cerrada). Volver a enviar el mismo matchId le cambia la hora.
  | {
      kind: 'match';
      id: string;
      matchId: string;
      matchAt: string;
      weekly: boolean;
      timeZone: string | null;
      subscription: PushTarget;
    }
  | { kind: 'match-removal'; id: string; matchId: string }
  // Formato antiguo, de cuando solo cabía un partido: solo llega de colas guardadas antes de
  // admitir varios. Hora del partido para el aviso con la app cerrada; sin hora, se cancela.
  | {
      kind: 'reminder';
      id: string;
      matchAt: string | null;
      subscription: PushTarget | null;
      weekly: boolean;
      timeZone: string | null;
    }
  // Salir de una rutina a medias: no cambia nada en la app, solo cuenta para saber dónde se abandona.
  | { kind: 'abandonment'; id: string; routineSlug: string; exerciseSlug: string; abandonedAt: string };

/** Petición al servidor para una acción. Todas devuelven el estado del jugador. */
export type ApiRequest = { method: 'POST'; path: string; body: unknown } | { method: 'DELETE'; path: string };

/**
 * POST con el cuerpo que espera el servidor en esa ruta. `RequestBodies` sale de los records Java
 * (api-contract.ts), así que tsc avisa de un campo mal escrito, que el servidor ignoraría sin error.
 */
function post<Path extends keyof RequestBodies['POST']>(path: Path, body: RequestBodies['POST'][Path]): ApiRequest {
  return { method: 'POST', path, body };
}

export function toRequest(mutation: Mutation): ApiRequest {
  switch (mutation.kind) {
    case 'completion':
      return post('/me/completions', {
        id: mutation.id,
        routineSlug: mutation.routineSlug,
        completedAt: mutation.completedAt,
      });
    case 'pain':
      return post('/me/pain', {
        id: mutation.id,
        zone: mutation.zone,
        score: mutation.score,
        context: mutation.context,
        recordedAt: mutation.recordedAt,
      });
    case 'enroll':
      return post('/me/enrollment', {
        id: mutation.id,
        programSlug: mutation.programSlug,
        startedAt: mutation.startedAt ?? null,
      });
    case 'match':
      return post('/me/matches', {
        id: mutation.matchId,
        matchAt: mutation.matchAt,
        weekly: mutation.weekly,
        timeZone: mutation.timeZone,
        subscription: mutation.subscription,
      });
    case 'match-removal':
      return { method: 'DELETE', path: `/me/matches/${encodeURIComponent(mutation.matchId)}` };
    case 'reminder':
      return post('/me/reminder', {
        matchAt: mutation.matchAt,
        subscription: mutation.subscription,
        weekly: mutation.weekly ?? false,
        timeZone: mutation.timeZone ?? null,
      });
    case 'abandonment':
      return post('/me/abandonments', {
        id: mutation.id,
        routineSlug: mutation.routineSlug,
        exerciseSlug: mutation.exerciseSlug,
        abandonedAt: mutation.abandonedAt,
      });
  }
}

/** Refleja la acción en el estado local sin esperar al servidor (mismas reglas que el backend). */
export function applyOptimistic(state: PlayerState, mutation: Mutation, content: Content | null): PlayerState {
  switch (mutation.kind) {
    case 'abandonment':
    case 'match':
    case 'match-removal':
    case 'reminder':
      return state;
    case 'completion': {
      if (state.recentCompletions.some((completion) => completion.id === mutation.id)) {
        return state;
      }
      return {
        ...state,
        recentCompletions: [
          { id: mutation.id, routineSlug: mutation.routineSlug, completedAt: mutation.completedAt },
          ...state.recentCompletions,
        ],
        // Hecha «igualmente» con el aviso de para y consulta en su zona: se guarda, pero el programa no avanza.
        enrollment: pausingAlert(state.alerts, routineZone(mutation.routineSlug, content))
          ? state.enrollment
          : advanceEnrollment(state.enrollment, mutation.routineSlug, content),
      };
    }
    case 'pain': {
      if (state.pain.some((entry) => entry.id === mutation.id)) {
        return state;
      }
      return {
        ...state,
        pain: [
          {
            id: mutation.id,
            zone: mutation.zone,
            score: mutation.score,
            context: mutation.context,
            recordedAt: mutation.recordedAt,
          },
          ...state.pain,
        ],
        // El nivel de riesgo lo recalcula el servidor al sincronizar.
        risk: state.risk.map((risk) => (risk.zone === mutation.zone ? { ...risk, lastPain: mutation.score } : risk)),
        alerts: alertsAfterPain(state.alerts, mutation.zone, mutation.score, content),
      };
    }
    case 'enroll': {
      const program = content?.programs.find((candidate) => candidate.slug === mutation.programSlug);
      const current = state.enrollment;
      if (!program || (current && current.programSlug === program.slug && !current.completed)) {
        return state;
      }
      return {
        ...state,
        enrollment: {
          programSlug: program.slug,
          currentWeek: 1,
          totalWeeks: program.weeks.length,
          sessionsDoneThisWeek: 0,
          sessionsPerWeek: program.sessionsPerWeek,
          routineSlug: program.weeks[0].routineSlug,
          completed: false,
          startedAt: mutation.startedAt ?? new Date().toISOString(),
        },
      };
    }
  }
}

/**
 * "Para y consulta" depende solo del último registro de la zona (como en `PainAlertService`), así que
 * pausa o reanuda el programa al momento. El aviso de dolor que dura días lo recalcula el servidor.
 */
function alertsAfterPain(alerts: PainAlert[], zone: string, score: number, content: Content | null): PainAlert[] {
  if (!content) {
    return alerts;
  }
  if (score < content.painRule.consultScore) {
    return alerts.filter((alert) => alert.zone !== zone || alert.kind !== 'HIGH_PAIN');
  }
  const name = content.zones.find((candidate) => candidate.code === zone)?.name ?? zone;
  return [
    ...alerts.filter((alert) => alert.zone !== zone),
    { zone, kind: 'HIGH_PAIN', message: highPainMessage(name, score) },
  ];
}

function routineZone(routineSlug: string, content: Content | null): string | null {
  return content?.routines.find((routine) => routine.slug === routineSlug)?.zone ?? null;
}

/** Una sesión más del programa; al llegar a las sesiones de la semana se abre la siguiente. */
function advanceEnrollment(
  enrollment: Enrollment | null,
  routineSlug: string,
  content: Content | null,
): Enrollment | null {
  if (!enrollment || enrollment.completed || enrollment.routineSlug !== routineSlug) {
    return enrollment;
  }
  const done = enrollment.sessionsDoneThisWeek + 1;
  if (done < enrollment.sessionsPerWeek) {
    return { ...enrollment, sessionsDoneThisWeek: done };
  }
  if (enrollment.currentWeek >= enrollment.totalWeeks) {
    return { ...enrollment, sessionsDoneThisWeek: done, completed: true };
  }
  const program = content?.programs.find((candidate) => candidate.slug === enrollment.programSlug);
  const nextWeek = program?.weeks.find((week) => week.week === enrollment.currentWeek + 1);
  if (!nextWeek) {
    return { ...enrollment, sessionsDoneThisWeek: done };
  }
  return { ...enrollment, currentWeek: nextWeek.week, sessionsDoneThisWeek: 0, routineSlug: nextWeek.routineSlug };
}

export function newId(): string {
  return crypto.randomUUID();
}
