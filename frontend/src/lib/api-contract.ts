// Generado por ApiContractTest (backend) a partir de la API de verdad: no se edita a mano.
// Respuestas: `npm run build` comprueba con tsc que encajan con types.ts. Solo guardan la forma:
// los textos y números son de relleno, y de cada lista queda un ejemplo por cada forma distinta.
// Peticiones: RequestBodies sale de los records Java que reciben cada cuerpo. sync.ts y api.ts
// envían con esos tipos, así que tsc avisa si la app manda un campo que el servidor no lee.
import type { Content, PlayerState, ReviewState } from './types';

export const content = {
  zones: [
    {
      code: 'ELBOW',
      name: 'texto',
      tagline: 'texto',
    },
    {
      code: 'KNEE',
      name: 'texto',
      tagline: 'texto',
    },
    {
      code: 'SHOULDER',
      name: 'texto',
      tagline: 'texto',
    },
  ],
  routines: [
    {
      slug: 'texto',
      name: 'texto',
      kind: 'PROGRAM',
      zone: 'ELBOW',
      summary: 'texto',
      totalSeconds: 0,
      equipment: [
        'texto',
      ],
      steps: [
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'ELBOW',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: 'texto',
          switchSides: true,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'ELBOW',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: null,
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'ELBOW',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: true,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'KNEE',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: 'texto',
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'KNEE',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: 'texto',
          switchSides: true,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'KNEE',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'KNEE',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: null,
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'KNEE',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: true,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'SHOULDER',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: 'texto',
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'SHOULDER',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: 'texto',
          switchSides: true,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'SHOULDER',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'SHOULDER',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: null,
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: 'SHOULDER',
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: true,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: null,
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: 'texto',
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: 'texto',
        },
        {
          order: 0,
          exerciseSlug: 'texto',
          name: 'texto',
          zone: null,
          instructions: 'texto',
          voiceCue: 'texto',
          equipment: null,
          switchSides: false,
          videoUrl: null,
          durationSeconds: 0,
          restSeconds: 0,
          dosage: null,
        },
      ],
    },
    {
      slug: 'texto',
      name: 'texto',
      kind: 'PROGRAM',
      zone: 'KNEE',
      summary: 'texto',
      totalSeconds: 0,
      equipment: [],
      steps: [],
    },
    {
      slug: 'texto',
      name: 'texto',
      kind: 'PROGRAM',
      zone: 'SHOULDER',
      summary: 'texto',
      totalSeconds: 0,
      equipment: [],
      steps: [],
    },
    {
      slug: 'texto',
      name: 'texto',
      kind: 'RECOVERY',
      zone: null,
      summary: 'texto',
      totalSeconds: 0,
      equipment: [],
      steps: [],
    },
    {
      slug: 'texto',
      name: 'texto',
      kind: 'WARMUP',
      zone: null,
      summary: 'texto',
      totalSeconds: 0,
      equipment: [],
      steps: [],
    },
  ],
  programs: [
    {
      slug: 'texto',
      name: 'texto',
      zone: 'ELBOW',
      summary: 'texto',
      sessionsPerWeek: 0,
      weeks: [
        {
          week: 0,
          title: 'texto',
          focus: 'texto',
          routineSlug: 'texto',
        },
      ],
    },
    {
      slug: 'texto',
      name: 'texto',
      zone: 'KNEE',
      summary: 'texto',
      sessionsPerWeek: 0,
      weeks: [],
    },
    {
      slug: 'texto',
      name: 'texto',
      zone: 'SHOULDER',
      summary: 'texto',
      sessionsPerWeek: 0,
      weeks: [],
    },
  ],
  review: {
    status: 'DRAFT',
    reviewerName: null,
    reviewerCredentials: null,
    reviewedOn: null,
  },
  painRule: {
    consultScore: 0,
    persistentScore: 0,
    persistentDays: 0,
  },
  pushPublicKey: null,
} satisfies Content;

export const me = {
  profile: {
    age: 0,
    weeklyHours: 0,
    level: 'INTERMEDIATE',
    createdAt: 'texto',
  },
  risk: [
    {
      zone: 'ELBOW',
      level: 'HIGH',
      score: 0,
      lastPain: 0,
      reasons: [
        'texto',
      ],
    },
    {
      zone: 'KNEE',
      level: 'MODERATE',
      score: 0,
      lastPain: 0,
      reasons: [],
    },
    {
      zone: 'SHOULDER',
      level: 'LOW',
      score: 0,
      lastPain: 0,
      reasons: [],
    },
  ],
  recommendedProgram: 'texto',
  enrollment: {
    programSlug: 'texto',
    currentWeek: 0,
    totalWeeks: 0,
    sessionsDoneThisWeek: 0,
    sessionsPerWeek: 0,
    routineSlug: 'texto',
    completed: false,
    startedAt: 'texto',
  },
  recentCompletions: [
    {
      id: 'texto',
      routineSlug: 'texto',
      completedAt: 'texto',
    },
  ],
  pain: [
    {
      id: 'texto',
      zone: 'ELBOW',
      score: 0,
      context: 'ONBOARDING',
      recordedAt: 'texto',
    },
    {
      id: 'texto',
      zone: 'ELBOW',
      score: 0,
      context: 'POST_MATCH',
      recordedAt: 'texto',
    },
    {
      id: 'texto',
      zone: 'KNEE',
      score: 0,
      context: 'CHECK_IN',
      recordedAt: 'texto',
    },
    {
      id: 'texto',
      zone: 'KNEE',
      score: 0,
      context: 'ONBOARDING',
      recordedAt: 'texto',
    },
    {
      id: 'texto',
      zone: 'KNEE',
      score: 0,
      context: 'POST_MATCH',
      recordedAt: 'texto',
    },
    {
      id: 'texto',
      zone: 'SHOULDER',
      score: 0,
      context: 'ONBOARDING',
      recordedAt: 'texto',
    },
  ],
  alerts: [
    {
      zone: 'ELBOW',
      kind: 'HIGH_PAIN',
      message: 'texto',
    },
  ],
  programPain: {
    beforeStart: {
      id: 'texto',
      zone: 'ELBOW',
      score: 0,
      context: 'ONBOARDING',
      recordedAt: 'texto',
    },
    latest: {
      id: 'texto',
      zone: 'ELBOW',
      score: 0,
      context: 'POST_MATCH',
      recordedAt: 'texto',
    },
  },
} satisfies PlayerState;

export const review = {
  status: 'DRAFT',
  reviewerName: 'texto',
  reviewerCredentials: 'texto',
  approved: 0,
  total: 0,
  items: [
    {
      key: 'texto',
      state: 'APPROVED',
      comment: null,
      reviewedAt: 'texto',
      outdated: false,
    },
    {
      key: 'texto',
      state: 'CHANGES',
      comment: 'texto',
      reviewedAt: 'texto',
      outdated: false,
    },
    {
      key: 'texto',
      state: 'PENDING',
      comment: null,
      reviewedAt: null,
      outdated: false,
    },
  ],
  riskWeights: [
    'texto',
  ],
  painMessages: [
    'texto',
  ],
} satisfies ReviewState;

/** Cuerpo que acepta cada ruta, por método y sin el /api del principio. Un campo con ? puede faltar o ir a null. */
export type RequestBodies = {
  POST: {
    '/me/abandonments': {
      id: string;
      routineSlug: string;
      exerciseSlug: string;
      abandonedAt?: string | null;
    };
    '/me/completions': {
      id: string;
      routineSlug: string;
      completedAt?: string | null;
    };
    '/me/enrollment': {
      id?: string | null;
      programSlug: string;
      startedAt?: string | null;
    };
    '/me/matches': {
      id: string;
      matchAt: string;
      subscription: {
        endpoint: string;
        p256dh: string;
        auth: string;
      };
      weekly?: boolean | null;
      timeZone?: string | null;
    };
    '/me/pain': {
      id: string;
      zone: string;
      score: number;
      context?: 'ONBOARDING' | 'POST_MATCH' | 'CHECK_IN' | null;
      recordedAt?: string | null;
    };
    '/me/reminder': {
      matchAt?: string | null;
      subscription?: {
        endpoint: string;
        p256dh: string;
        auth: string;
      } | null;
      weekly?: boolean | null;
      timeZone?: string | null;
    };
    '/players': {
      age: number;
      weeklyHours: number;
      level: 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED';
      discomfort: Record<string, number>;
      healthDataConsent: boolean;
      club?: string | null;
    };
  };
  PUT: {
    '/review/items/{key}': {
      verdict: 'APPROVED' | 'CHANGES';
      comment?: string | null;
    };
    '/review/reviewer': {
      name?: string | null;
      credentials?: string | null;
    };
  };
};
