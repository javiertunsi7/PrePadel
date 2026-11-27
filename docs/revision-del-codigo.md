# Revisiones del código

Hallazgos de las revisiones del código y en qué quedaron. Las etiquetas (S1, L2...) sirven para
pedir el arreglo de uno en concreto. Lo que sigue abierto no está en la lista de pendientes de
`CLAUDE.md`: entra en ella solo si Javier lo decide.

## Seguridad y legibilidad (2026-11-23)

### Seguridad y robustez

| | Hallazgo | Estado |
| --- | --- | --- |
| S1 | Las contraseñas de `/revision` y del panel no tenían longitud mínima ni tope de intentos | Arreglado en `f6aff83`: con menos de 15 caracteres la página no existe, y 10 fallos desde una conexión la dejan una hora sin entrar |
| S2 | Un 401 borraba el token, la cola sin enviar (dolor incluido) y los partidos, sin forma de recuperarlos | Arreglado en `f6aff83`: un 401 deja todo donde está e Inicio ofrece «Empezar de cero» |
| S3 | Detrás de un proxy con IP pública, todos los jugadores comparten el tope de altas | Arreglado en `901cc03` con `PREPADEL_TRUSTED_PROXIES`. Hay que configurarlo al elegir alojamiento: ver [La IP de cada jugador](despliegue.md#la-ip-de-cada-jugador) |
| S4 | `push-sw.js` aceptaba `//otro-dominio` como dirección de la notificación | Arreglado en `f6aff83`: solo abre direcciones de la propia app |
| S5 | Un partido semanal con fecha muy antigua hacía dar una vuelta por cada semana pasada | Arreglado en `f6aff83`: salta las semanas pasadas de una vez |
| S6 | No se vigilan las dependencias: ni Dependabot ni `npm audit` en el CI | Abierto. `npm audit` manda la lista de paquetes al registro de npm; Dependabot se activa con un fichero `.github/dependabot.yml` |

### Legibilidad (buena en general)

| | Hallazgo | Estado |
| --- | --- | --- |
| L1 | Componentes largos: `Onboarding.tsx` es un solo componente con un `if (step === ...)` por paso, y `RoutineRunner` (en `RoutineScreen.tsx`) ronda las 215 líneas | Abierto |
| L2 | La ruta antigua de un solo partido (`POST /api/me/reminder`, `ReminderRequest`, `setLegacyMatch`, `LEGACY_MATCH` y la acción `'reminder'` de la cola) está repartida por varios sitios y no tiene fecha para quitarla | Abierto. Solo la usan colas guardadas en el móvil antes de admitir varios partidos |
| L3 | La página del panel (`AdminPanelController`) rellena 9 huecos por posición | Abierto |
| L4 | Detalles: orden de los campos en los constructores de `PlayerController` y `ProgressService`, y `Collectors` con el nombre completo en `ReviewService` | Abierto |
| L5 | No hay linter ni formateador | Abierto. ESLint con las reglas de los hooks de React sería una dependencia nueva de desarrollo, así que necesita el visto bueno de Javier |
