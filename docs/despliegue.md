# Desplegar PrePádel

## Qué se despliega

Dos piezas:

- **Una imagen Docker** ([Dockerfile](../Dockerfile)) con un único servidor que sirve la web
  y la API. No hay que alojar el frontend aparte.
- **Una base de datos PostgreSQL**, mejor gestionada por el propio alojamiento (copias de
  seguridad incluidas).

La imagen se configura con tres variables de entorno. Si falta alguna, la app no arranca:

| Variable | Ejemplo |
| --- | --- |
| `DATABASE_JDBC_URL` | `jdbc:postgresql://servidor:5432/prepadel` |
| `DATABASE_USER` | `prepadel` |
| `DATABASE_PASSWORD` | la que dé el alojamiento |
| `PREPADEL_ADMIN_PASSWORD` | opcional: contraseña larga y aleatoria para el panel de retención (`/api/admin/panel`; el usuario da igual). Sin ella, o con menos de 15 caracteres, el panel no existe |
| `PREPADEL_REVIEW_PASSWORD` | opcional: contraseña larga y aleatoria para la pantalla `/revision`, donde el fisio aprueba el contenido. Distinta de la del panel: es la que le das a él. Sin ella, o con menos de 15 caracteres, la revisión no existe |
| `PREPADEL_CLUBS` | opcional: códigos de los clubes que reparten la app, separados por comas (`padel-elche,club-norte`: minúsculas, cifras y guiones). Cada club recibe su enlace, `https://tu-dominio/?club=padel-elche`, y el panel separa la retención por club. Un código que no esté aquí se ignora |
| `PREPADEL_PUSH_PUBLIC_KEY`, `PREPADEL_PUSH_PRIVATE_KEY` | opcionales: claves del aviso del partido con la app cerrada. Se generan **una sola vez** con `cd backend && ./mvnw -q compile && java -cp target/classes com.prepadel.reminder.VapidKeyGenerator`. No se cambian después: cambiarlas deja sin aviso a quien ya se suscribió. La privada es secreta |
| `PREPADEL_PUSH_SUBJECT` | con las dos anteriores: tu contacto, `mailto:tu-correo` o `https://tu-dominio`. Lo ven Google, Apple y Mozilla si hay un problema con los envíos |
| `PREPADEL_TRUSTED_PROXIES` | solo si el proxy del alojamiento llega desde una IP pública: expresión regular con sus IP. Ver [La IP de cada jugador](#la-ip-de-cada-jugador) |

Las dos contraseñas internas se pueden generar con `openssl rand -base64 18` (sale una de 24
caracteres; en Windows, desde Git Bash). Tras 10 contraseñas equivocadas desde la misma
conexión, esa conexión espera una hora, aunque después acierte.

Muchos alojamientos dan la conexión en una sola dirección del tipo
`postgres://usuario:clave@servidor:5432/base`. Hay que partirla: la dirección pasa a ser
`jdbc:postgresql://servidor:5432/base`, y el usuario y la clave van en sus variables.

Otros datos que suele pedir el alojamiento:

- **Puerto:** 8080. Si el alojamiento define la variable `PORT`, la app la respeta.
- **Comprobación de salud:** `GET /actuator/health`. Responde `{"status":"UP"}` cuando la app
  y su base de datos funcionan.
- **Memoria:** probada con un límite de 512 MB: arranca en unos 12 segundos y ocupa unos
  270 MB. Sin límite sube hasta unos 500 MB. No está probada con muchos jugadores a la vez.

## La IP de cada jugador

El tope de altas (20 por hora) y el de contraseñas equivocadas (10 por hora) se cuentan por
conexión. Detrás del proxy HTTPS del alojamiento, la app saca la IP de cada jugador de la
cabecera `X-Forwarded-For`, pero solo se fía de ella si el proxy le llega desde una IP privada
(10.x, 172.16.x a 172.31.x, 192.168.x, 100.64.x a 100.127.x o 127.x). Es lo habitual cuando el
proxy es del propio alojamiento.

Si el proxy llega desde una IP pública (por ejemplo, una CDN delante del alojamiento), todos los
jugadores parecen la misma conexión: tras 20 altas en una hora nadie más puede crear su plan, y
10 contraseñas equivocadas cierran el panel y `/revision` a todo el mundo. Entonces define
`PREPADEL_TRUSTED_PROXIES` con una expresión regular que case **solo** con las IP de ese proxy,
por ejemplo `203\.0\.113\.\d+` si usa las 203.0.113.x. Nunca `.*` ni rangos de más: cualquiera
puede añadir IP inventadas a esa cabecera, y si la app se fía de ellas se salta los topes.

Si el registro de la app dice «Tope de altas alcanzado» mientras se apuntan jugadores normales
(en un club, por ejemplo), o «Tope de contraseñas alcanzado» cuando ni el fisio ni tú os habéis
equivocado tantas veces, es lo primero que hay que revisar.

## Probarlo en tu equipo igual que en producción

Con Docker Desktop abierto:

```bash
docker compose up --build
```

Abre <http://localhost:8090>. Es la imagen real con un PostgreSQL propio; no toca el backend
de desarrollo ni sus datos. La primera vez tarda unos minutos en construirse.

Para pararla y borrar esa base de datos de prueba:

```bash
docker compose down --volumes
```

## Pasos en el alojamiento

Sirve cualquiera que construya una imagen desde un `Dockerfile` y ofrezca PostgreSQL.
Elige una región de la Unión Europea: el registro de dolor es un dato de salud.

1. Crea la base de datos PostgreSQL y apunta servidor, puerto, nombre, usuario y contraseña.
2. Crea el servicio web a partir de este repositorio de GitHub (el `Dockerfile` está en la raíz).
3. Define las variables de entorno de la tabla: las tres de la base de datos y las opcionales
   que vayas a usar. Mira también en la documentación del alojamiento desde qué IP llega su
   proxy HTTPS: si es pública, define `PREPADEL_TRUSTED_PROXIES` (ver
   [La IP de cada jugador](#la-ip-de-cada-jugador)). Sin ella, cualquiera que falle 10
   contraseñas cierra el panel y `/revision` a todo el mundo durante una hora.
4. Indica `/actuator/health` como comprobación de salud.
5. Asigna el dominio. El HTTPS lo pone el alojamiento; la app instalable (PWA) no funciona sin él.
6. Comprueba que `https://tu-dominio/actuator/health` responde `UP` y abre la web.

La primera vez que arranca, la app crea sola las tablas y carga los ejercicios. En cada
actualización aplica las migraciones nuevas antes de atender peticiones.

## Actualizar

Cada cambio en `main` pasa por los tests automáticos de GitHub
([.github/workflows/ci.yml](../.github/workflows/ci.yml)): backend con H2 y con PostgreSQL,
frontend, y construcción de la imagen. Si el alojamiento está conectado al repositorio,
redespliega solo; conviene configurarlo para que espere a que esos tests pasen.

## Sin Docker

También se puede generar un único jar y ejecutarlo donde haya Java 25:

```bash
cd frontend && npm ci && npm run build
cd ../backend && ./mvnw -Pweb package
java -jar target/prepadel-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

Las tres variables de entorno hacen falta igual.

## Antes de dar el enlace a los clubes

- [ ] Copias de seguridad de la base de datos activadas en el alojamiento.
- [ ] Política de privacidad publicada: se guardan datos de salud.
- [ ] Probado en un Android y un iPhone: instalar la app, hacer una rutina con voz y
      repetirla en modo avión.
- [ ] Decidido cómo se presenta el piloto mientras el contenido siga en borrador (la app ya
      lo avisa en Perfil y en la galería de ejercicios).
- [ ] Cada club tiene su código en `PREPADEL_CLUBS` y su enlace `https://tu-dominio/?club=código`
      (el QR del cartel se hace con cualquier generador a partir de ese enlace). El panel
      enseña cada club configurado aunque aún tenga 0 jugadores: si uno no sale, falta en la
      variable. En iPhone, la app instalada en la pantalla de inicio no comparte datos con
      Safari: si alguien la instala antes de crear su plan, su club no se cuenta.

Sigue pendiente, y conviene antes de abrirla a más gente: un límite de altas por minuto en
`POST /api/players` y la cuenta recuperable. Está en
[movil-y-siguientes-pasos.md](movil-y-siguientes-pasos.md).
