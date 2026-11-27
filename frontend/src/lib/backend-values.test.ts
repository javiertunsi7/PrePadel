// Valores que existen a la vez en el backend y en la app. Si alguien cambia uno de los dos lados,
// este test avisa. Lee el código Java tal cual, como el test de ilustraciones lee el catálogo.
import painAlertService from '../../../backend/src/main/java/com/prepadel/pain/PainAlertService.java?raw';
import reminderService from '../../../backend/src/main/java/com/prepadel/reminder/ReminderService.java?raw';
import { describe, expect, it } from 'vitest';
import { highPainMessage } from './copy';
import { LEAD_MINUTES, MAX_MATCHES } from './reminder';

function javaValue(source: string, pattern: RegExp): string {
  const match = source.match(pattern);
  if (!match) {
    throw new Error(`No encuentro ${pattern} en el código del backend: ¿ha cambiado de nombre?`);
  }
  return match[1];
}

describe('valores compartidos con el backend', () => {
  it('el tope de partidos con aviso es el mismo', () => {
    expect(Number(javaValue(reminderService, /int MAX_MATCHES = (\d+);/))).toBe(MAX_MATCHES);
  });

  it('el aviso del partido llega con la misma antelación con la app abierta y cerrada', () => {
    expect(Number(javaValue(reminderService, /Duration LEAD = Duration\.ofMinutes\((\d+)\);/))).toBe(LEAD_MINUTES);
  });

  it('el aviso de «para y consulta» sin cobertura dice lo mismo que el del servidor', () => {
    const template = javaValue(painAlertService, /String HIGH_PAIN_MESSAGE = "([^"]*)";/);

    expect(highPainMessage('Codo', 8)).toBe(template.replace('%s', 'Codo').replace('%d', '8'));
  });
});
