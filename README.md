# PrePádel

Preparación física y prevención de lesiones para jugadores amateur de pádel (35 a 55 años):
rutinas de 10 minutos para codo, hombro y rodilla.

- **Backend:** Java 25 + Spring Boot 4 (`backend/`)
- **Frontend:** React 19 + TypeScript + Vite, instalable en el móvil como PWA (`frontend/`)
- **Tests:** JUnit + MockMvc en el backend, Vitest + Testing Library en el frontend, y
  GitHub Actions para pasarlos en cada cambio
- **Producción:** una imagen Docker con un solo servidor (web + API) y PostgreSQL

## Qué hace el MVP

| Funcionalidad | Estado |
| --- | --- |
| Cuestionario inicial (edad, horas, nivel, molestias) y perfil de riesgo por zona | Hecho |
| Rutina del día: calentamiento prepartido y recuperación, con temporizador y voz | Hecho. Cada ejercicio lleva una ilustración animada; los vídeos aún no existen (el campo `video_url` está preparado) |
| Programas de 4 semanas por zona con progresión de carga | Hecho: codo, hombro y rodilla |
| Registro de dolor en un toque (0 a 10) y aviso de "para y consulta" | Hecho. El aviso pausa el programa de esa zona: una sesión hecha igualmente se guarda, pero no cuenta |
| Recordatorio 30 minutos antes de cada partido | Hecho: hasta 4 partidos a la vez, y cada uno puede repetirse cada semana. Con la app abierta avisa la propia app; con la app cerrada, el servidor manda el aviso por Web Push si tiene sus claves (`prepadel.push.*`). Aún sin probar en un móvil real |

Además, fuera de esas cinco: «Descargar mis datos» en Perfil y el código de club (enlace
`/?club=código`), que separa la retención por club en el panel interno.

Las tres decisiones de arquitectura del documento de producto están aplicadas:

1. **Rutinas como datos.** Ejercicios, duraciones y progresiones viven en tablas
   (`backend/src/main/resources/db/migration`), no en código.
2. **Offline first.** La app guarda en el móvil el catálogo y el estado del jugador; lo que
   se hace sin cobertura queda en cola y se envía solo al recuperarla (`frontend/src/lib/store.tsx`).
3. **Manos libres.** Voz que anuncia cada ejercicio, pitidos en los últimos segundos, cuenta
   atrás gigante y pantalla siempre encendida (`frontend/src/screens/RoutineScreen.tsx`).

> **Importante:** los ejercicios son un borrador. Deben ser revisados y firmados por un
> fisioterapeuta antes de publicar la app; lo hace pieza a pieza en `/revision`. Mientras la
> tabla `content_review` diga `DRAFT`, la propia app lo avisa en Perfil, en la galería de
> ejercicios y al cerrar un programa.

## Arrancar en local

Necesitas Java 25 y Node 24. Dos terminales:

```bash
cd backend
./mvnw spring-boot:run        # en PowerShell o cmd: .\mvnw.cmd spring-boot:run
```

```bash
cd frontend
npm install
npm run dev
```

Abre <http://localhost:5173>. El frontend redirige `/api` al backend (puerto 8080).
Los datos se guardan en `backend/data/` (base de datos H2 en fichero, fuera de git);
bórrala para empezar de cero.

## Como en producción

Con Docker Desktop abierto, esto construye la imagen real y la arranca con su PostgreSQL:

```bash
docker compose up --build
```

Abre <http://localhost:8090>. En producción el mismo servidor sirve la web y la API, la base
de datos es PostgreSQL y se configura con tres variables de entorno. La guía completa, con
los pasos en el alojamiento, está en [docs/despliegue.md](docs/despliegue.md).

## Tests

```bash
cd backend && ./mvnw test      # riesgo, dolor, contenido, API completa, avisos push, revisión, panel y servidor web
cd frontend && npm test        # reproductor, sincronización offline, ilustraciones y pantallas
cd frontend && npm run build   # comprobación de tipos (también contra la API) + build de producción (PWA)
```

GitHub pasa todo esto en cada cambio a `main` y en cada pull request
([.github/workflows/ci.yml](.github/workflows/ci.yml)), repite los tests del backend contra
PostgreSQL y construye la imagen Docker.

Algunos tests vigilan las reglas del proyecto:

- `ContentCatalogTest`: todas las rutinas duran entre 8 y 12 minutos y cada zona tiene su
  programa de 4 semanas.
- `MigrationsUnchangedTest`: guarda la huella de cada migración, para que nadie edite una ya
  desplegada.
- `ApiContractTest`: escribe la forma real de la API en `frontend/src/lib/api-contract.ts`
  (generado, no se edita a mano) y `npm run build` la compara con `types.ts`. También escribe
  el cuerpo que acepta cada petición, sacado de los records Java, y la app envía con esos
  tipos: un campo mal escrito no compila. Si cambias la API, el test reescribe el fichero y
  falla una vez: ajusta la app y sube los dos.
- `backend-values.test.ts`: los valores que se repiten en Java y en TypeScript coinciden.

## Estructura

```
backend/src/main/java/com/prepadel/
  content/    zonas, ejercicios, rutinas y programas (solo lectura)   GET /api/content
  player/     cuestionario, token del móvil y estado del jugador;     /api/players, /api/me
              tope de altas por conexión y códigos de club
  risk/       perfil de riesgo orientativo
  pain/       registro de dolor y regla de "para y consulta"
  progress/   programa activo, rutinas completadas y abandonadas
  reminder/   aviso de cada partido con la app cerrada (Web Push)
  review/     revisión del contenido por el fisio                     /api/review
  stats/      panel de retención, solo totales                        /api/admin
  web/        en producción sirve la web junto a la API; contraseñas de las páginas
              internas y cabeceras de seguridad
backend/src/main/resources/db/migration/
  V1__schema.sql          tablas
  V2__seed_content.sql    contenido inicial (borrador)
  V3 a V8                 rutinas abandonadas, aviso del partido, revisión del fisio,
                          partido semanal, club del jugador y varios partidos por jugador

frontend/src/
  lib/            api, store offline (cola de envíos), reproductor, voz, recordatorio
  screens/        Onboarding, Home, RoutineScreen, Programs, ProgramDetail, Pain, Profile,
                  Exercises y Review (la revisión del fisio, en /revision)
  components/     bola de la marca, iconos, escala de dolor, anillo de cuenta atrás, ficha de
                  ejercicio y cierre del programa
  illustrations/  figura articulada que dibuja y anima cada ejercicio
```

## Ilustraciones de los ejercicios

Cada ejercicio se enseña con una figura esquemática animada: en el reproductor, en la lista
de cada rutina (miniatura), en la ficha "cómo se hace" y en la galería (Perfil → Ver todos
los ejercicios). No son imágenes: cada ejercicio se describe con unas pocas posturas clave en
[frontend/src/illustrations/catalog.ts](frontend/src/illustrations/catalog.ts) y el motor
([engine.ts](frontend/src/illustrations/engine.ts)) calcula el movimiento. Pesan poco y
funcionan sin cobertura.

- Están dibujadas a partir del texto de cada ejercicio y el fisioterapeuta las revisa en
  `/revision`, junto a cada ejercicio. A diferencia del resto del contenido, cambiar un dibujo
  ya aprobado no devuelve la app a borrador: hay que pedirle que lo vuelva a mirar.
- Cuando un ejercicio tenga `video_url`, la app enseña el vídeo en lugar del dibujo.
- Para añadir o corregir una: edita sus posturas en `catalog.ts` y míralas en
  <http://localhost:5173/dev/ilustraciones> (solo existe en desarrollo; admite `?animadas`,
  `?grande` y `?solo=texto`).
- Un test comprueba que todos los ejercicios del backend tienen ilustración, que ninguna se
  sale del lienzo y que el movimiento no da saltos.

## API

| Método y ruta | Qué hace |
| --- | --- |
| `GET /api/content` | Catálogo completo: zonas, rutinas con sus pasos, programas, regla de dolor y estado de la revisión |
| `POST /api/players` | Cuestionario inicial, con el club si se llegó por su enlace. Devuelve el token (una sola vez) y el estado del jugador |
| `GET /api/me` | Estado del jugador: perfil, riesgo, programa activo, rutinas hechas, dolor y avisos |
| `GET /api/me/export` | «Descargar mis datos»: todo lo que el servidor guarda del jugador |
| `POST /api/me/enrollment` | Empezar un programa |
| `POST /api/me/completions` | Rutina terminada |
| `POST /api/me/abandonments` | Rutina dejada a medias y en qué ejercicio |
| `POST /api/me/pain` | Registro de dolor |
| `POST /api/me/matches` | Partido con aviso por Web Push (hasta 4; con el mismo id, cambia la hora) |
| `DELETE /api/me/matches/{id}` | Quita un partido y su aviso |
| `POST /api/me/reminder` | Formato antiguo, de un solo partido: solo lo usan colas guardadas en el móvil antes de admitir varios |
| `DELETE /api/me` | Borra al jugador y todos sus datos |
| `GET /api/review`, `PUT /api/review/reviewer`, `PUT /api/review/items/{clave}` | Revisión del fisio: estado de cada pieza, su firma y su veredicto pieza a pieza |
| `GET /api/admin/panel`, `GET /api/admin/stats` | Panel de retención (página y totales en JSON), también por club |

Todo lo que cuelga de `/api/me` lleva `Authorization: Bearer <token>`. El jugador es anónimo:
no se guarda nombre ni email, y del token solo se almacena el hash. La revisión y el panel
piden su contraseña (`prepadel.review.password` y `prepadel.admin.password`): sin ella, o con
menos de 15 caracteres, responden 404, y tras 10 contraseñas equivocadas desde una conexión,
esa conexión espera una hora.

## Cambiar el contenido

Añade una migración nueva (la siguiente es `V9__lo_que_cambia.sql`) con los `insert` o
`update`, y añade su huella en `MigrationsUnchangedTest`: el test falla y dice cuál es. No
edites `V1` a `V8`: Flyway comprueba que no cambien, y ese test también. Si cambias algo que
el fisio ya aprobó, la app vuelve a borrador al arrancar hasta que lo apruebe de nuevo en
`/revision`. Los umbrales de la regla de dolor están en
`backend/src/main/resources/application.properties` (`prepadel.pain.*`).

## Si tu usuario de Windows tiene ñ o tildes

Java falla al abrir sockets cuando la carpeta de usuario tiene caracteres no ASCII
(`Unable to establish loopback connection`). El backend ya lo esquiva al arrancar
(`PrepadelApplication`). Si te pasa con otras herramientas Java, define la variable de
entorno `JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:\Windows\Temp`.

## Siguientes pasos

Qué falta para publicar, cómo llevarla a las tiendas de iOS y Android y en qué orden:
[docs/movil-y-siguientes-pasos.md](docs/movil-y-siguientes-pasos.md).
