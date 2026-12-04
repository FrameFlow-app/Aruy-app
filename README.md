# Aruy

Aruy conecta a trabajadores independientes de oficios en Quito que necesitan conseguir más clientes con personas que buscan servicios confiables, rápidos y sin intermediarios.

Proyecto de los cursos Programación Móvil y Emprendimiento Tecnológico (PUCE). Lema: **la confianza que ofrecemos con los datos y la seguridad**.

Con el apoyo de la **Unidad Educativa Fe y Alegría José María Vélaz**, aliado del proyecto.

## Descargar

- **APK estable (siempre la última versión):** https://github.com/FrameFlow-app/Aruy-app/releases/latest/download/aruy.apk
- **Versión actual, v1.0.0:** https://github.com/FrameFlow-app/Aruy-app/releases/tag/v1.0.0
- El APK se instala como **"Aruy (APK)"** y convive en el mismo celular con la versión de Google Play (tienen otro identificador y otra firma).
- Aruy también está en **prueba cerrada de Google Play**.

## Equipo FrameFlow

| Integrante | Rol |
|---|---|
| Gloria Chushig | Product Owner / Arquitecto de Datos |
| Alisson Basantes | Scrum Master / Edge AI y Git |
| David Tapia | Desarrollo Frontend y UI/UX |
| Karol Moreno | DevOps, gestión ágil y QA |

## Cómo está hecho

```
App Android (Kotlin + Jetpack Compose)
   │  ML Kit en el teléfono: etiqueta y valida las fotos antes de subirlas
   │  HTTPS
   ▼
API REST (Node.js + Express, en Render)
   ├──► Neon (PostgreSQL): usuarios, perfiles, servicios, calificaciones, suscripciones
   └──► Supabase Storage: fotos de los trabajos y de perfil (solo WebP)
```

- **App:** Kotlin, Jetpack Compose (Material 3), **Clean Architecture + MVVM** (capas `domain`, `data` y `ui`; el dominio es Kotlin puro con las **interfaces de los repositorios** y los **casos de uso**; los repositorios `*Impl` viven en `data`), flujo unidireccional de datos con `StateFlow`, Room (catálogo guardado en el teléfono, más favoritos, bloqueados, vistos, contactos y reportes), Retrofit + OkHttp, DataStore, Coil, ML Kit Image Labeling, corrutinas.
- **Catálogo con Room como fuente única (offline-first):** la pantalla siempre lee de la base local y la red solo la actualiza, así el catálogo se ve también sin conexión. La base está en la **versión 4** y tiene **migraciones reales** (`Migraciones.kt`, con prueba instrumentada): de la 2 a la 3 conserva favoritos, bloqueados y vistos, y de la 3 a la 4 agrega `categoriaOtro` y `prestadorOficios` a `servicios_cache`.
- **Navegación tipada:** cada pantalla es un destino `@Serializable` (`Destinos.kt`), sin rutas escritas a mano.
- **Diseño:** Material 3 con **Google Fonts** descargables, **color dinámico (Material You)** en Android 12 o superior y **diseño adaptable** a teléfonos, tabletas y pantallas plegables con `WindowSizeClass` (columnas de tarjetas y ancho máximo de formularios según la ventana).
- **Servidor:** carpeta `arruy-backend`. Node.js 20.9 o superior, Express 5, `pg`, `bcryptjs`, `jsonwebtoken`, `helmet`, `express-rate-limit`, `sharp` (convierte las fotos a WebP) y Swagger en `/docs`.
- **Base de datos:** Neon (PostgreSQL). **Fotos:** Supabase Storage (bucket público `aruy-portafolio`; la base solo guarda la ruta).

## Qué hace

- **Una sola cuenta con el mismo correo.** Cualquier persona con cuenta busca, contacta y califica. Quien ofrece servicios además tiene Panel, Servicios y Portafolio, y también puede explorar el catálogo (pestaña *Explorar*).
- **Catálogo y búsqueda:** categorías, filtros, detalle del servicio, perfil público del prestador, contacto por WhatsApp y opiniones de 1 a 5.
- **Solicitudes dentro de la app:** quien busca un servicio toca *Enviar solicitud en Aruy* y escribe qué necesita; el prestador la **acepta o rechaza** (con un mensaje opcional) y puede marcarla como completada. El teléfono de cada persona solo se comparte con la otra **cuando la solicitud se acepta**. Quien la envió puede cancelarla.
- **Avisos:** numerito en el Inicio, el Perfil y el Panel, aviso en pantalla cuando llega algo nuevo y **notificación del sistema** aunque la app esté cerrada (consulta ligera cada 15 minutos con WorkManager, sin Firebase). El permiso de notificaciones se pide cuando sirve de algo, no al abrir la app.
- **Sesión que no se pierde:** el token dura 30 días y se **renueva solo** al abrir la app cuando le quedan menos de 20; si algún día se cierra la sesión, la app dice por qué y cuándo.
- **"Quiero ofrecer servicios":** quien se registró como contratante puede pasar a prestador **con la misma cuenta** (tarjeta en el Inicio y en el Perfil), sin crear otra.
- **Foto de perfil:** se elige al crear la cuenta (opcional) o desde *Editar perfil*; el servidor la deja en WebP de 512 px y le quita la ubicación.
- **Oficios:** 19 categorías; "Otros" pide escribir qué servicio se ofrece. Un prestador puede tener **hasta 3 oficios**, incluido uno escrito por él.
- **Prestador:** publicar, editar, pausar y borrar servicios (máximo 2 servicios por prestador); portafolio de hasta 3 fotos por servicio; perfil (oficios, zona, años de experiencia); interruptor "Recibiendo solicitudes"; Aruy Pro (suscripción **simulada**, no se cobra nada).
- **Rol administrador (monitoreo):** el técnico de la institución ve, en la pestaña *Monitoreo*, cuántas personas se registran (total, nuevas por semana, activas hoy y un gráfico de 30 días), el espacio usado de la base de datos (Neon), de las fotos (Supabase) y la memoria del servidor. Hay alertas al 80 % y al 90 % ("la base de datos está a punto de llenarse") y una **notificación del sistema** cuando sube el nivel de alerta (revisión cada ~15 minutos). De cada usuario ve solo nombre, rol y fechas (sin correo ni teléfono).
- **Cuenta y privacidad:** sesión que se conserva al cerrar la app (token cifrado con Android Keystore), ajustes de tema y tamaño de texto, eliminar la cuenta (borra de verdad los datos y las fotos) y páginas de privacidad en `docs/`.

## IA en el teléfono (ML Kit)

Cada foto que sube un prestador se analiza **en su celular** con el etiquetador de imágenes de ML Kit (las fotos no se mandan a ningún servicio de IA). Con las etiquetas, la app comprueba que la foto corresponda al servicio:

1. Lee el **título y la descripción** del servicio ("Limpieza de casas", "Desarrollo de apps"...) para saber qué se espera ver: una casa por dentro, pantallas, plantas, etc. Hay 13 tipos de servicio.
2. Si el tipo es conocido, la foto debe tener **al menos una etiqueta esperada**. Si no, la app **avisa** (*"No pudimos reconocer en esta foto un trabajo de «…». Detectamos: …"*) y deja elegir **"Subirla igual"**: ya no la rechaza.
3. Con una selfie o una calle (sin obra) también avisa. Si el título no corresponde a ningún tipo, solo avisa de lo claramente ajeno.
4. Al aceptar una foto, la app muestra lo que vio la IA.

**Límite honesto:** el modelo base de ML Kit conoce unas 430 etiquetas generales (no existen "escoba", "tubería" ni "libro"), así que es un **filtro de confianza**, no una prueba de que cada foto sea un trabajo real. El código está en `app/src/main/java/ec/edu/puce/aruy/domain/catalogo/ValidadorFotoOficio.kt`.

### Filtro de contenido para adultos (servidor)

- **nsfwjs** (MobileNetV2) en el backend revisa cada foto de servicio y de perfil **antes de guardarla**. Si parece contenido +18, responde **422** y no la guarda.
- Umbrales ajustables: `NSFW_UMBRAL_PORN` (0.6) y `NSFW_UMBRAL_SEXY` (0.85).
- **Límite honesto:** es un filtro automático, no una garantía. Si el modelo falla, la foto pasa y el panel de administración lo avisa.
- **Diseño para ahorrar memoria:** el modelo no vive en el servidor principal. Corre en un **proceso hijo** (`moderacion-worker.js`) que se lanza con la primera foto y se **apaga solo** tras `NSFW_INACTIVIDAD_MS` (2 min por defecto) sin fotos, así la memoria vuelve al sistema. El hijo usa TensorFlow con backend **WASM** (los `.wasm` vienen en `node_modules`, sin descargas); si no carga, cae a CPU. Las fotos se procesan de una en una (hasta 6 en espera; si hay más, 503). Si el hijo muere o tarda más de `NSFW_TIMEOUT_MS` (30 s, incluye la carga en frío), la foto pasa y `GET /admin/resumen` lo marca (`moderacion_activa` y `moderacion_estado`: dormido, cargando, activo o inactivo); la siguiente foto reintenta.
- **Consumo (medido en local, Windows, Node 24, foto de 800x600):**

| | Antes (en el servidor, CPU) | Ahora (hijo con WASM) |
|---|---|---|
| Servidor en reposo | ~60 MB | ~59 MB |
| Con el modelo cargado | ~400 MB (para siempre) | servidor ~60 MB + hijo ~355 MB (solo mientras hay fotos) |
| Primera foto (en frío) | 5,3 s | 3,4 s |
| Fotos siguientes | 1,0 s | ~0,055 s |
| Tras 2 min sin fotos | ~400 MB | ~59 MB (el hijo ya no existe) |

  WASM no reduce el pico de memoria (lo causa la carga del modelo, no el backend), pero acelera cada foto unas 14 veces; lo que devuelve la memoria es apagar el hijo. En Render gratis (512 MB) el pico (servidor + hijo) ronda los 420-450 MB solo durante las ráfagas de fotos.

## Cómo ejecutarlo

### Servidor (`arruy-backend`)

```bash
cd arruy-backend
npm install
cp .env.example .env     # en Windows: copy .env.example .env  (y llenar los valores)
npm start                # http://localhost:3000
npm test                 # pruebas automáticas
```

Documentación interactiva de la API: `http://localhost:3000/docs` (en la nube: https://aruy-api.onrender.com/docs).

Base de datos: al encender, el servidor **prepara solo** lo que falte (`esquema.js`, todo con `IF NOT EXISTS`, sin borrar nada): la columna `usuarios.fecha_nacimiento` (Aruy es solo para mayores de 18 años) y la tabla `solicitudes`. Los mismos comandos están en `arruy-backend/db/*.sql` por si prefieren ejecutarlos a mano en el SQL Editor de Neon.

Variables del archivo `.env` (nunca se sube a GitHub):

| Variable | Para qué sirve |
|---|---|
| `DATABASE_URL` | Conexión a Neon (PostgreSQL) |
| `JWT_SECRET` | Clave para firmar las sesiones (larga y aleatoria) |
| `SMTP_USER`, `SMTP_PASS` | Opcionales. Cuenta de Gmail (con contraseña de aplicación) que envía el código de recuperar la contraseña |
| `JWT_EXPIRES_IN` | Opcional. Duración de la sesión (por defecto `30d`) |
| `PORT` | Opcional. Puerto (Render lo define solo) |
| `SUPABASE_URL` | Dirección del proyecto de Supabase |
| `SUPABASE_SECRET_KEY` | Clave secreta de Supabase (solo vive en el servidor) |
| `SUPABASE_STORAGE_BUCKET` | Nombre del bucket (`aruy-portafolio`) |
| `ADMIN_EMAILS` | Correos (separados por coma) que pasan a ADMIN al arrancar el servidor. El rol admin no se puede elegir al registrarse; la persona debe volver a iniciar sesión |
| `LIMITE_BD_MB`, `LIMITE_STORAGE_MB` | Límites del plan gratis para los porcentajes y alertas del panel (512 y 1024 MB) |
| `NSFW_UMBRAL_PORN`, `NSFW_UMBRAL_SEXY` | Opcionales. Umbrales del filtro de fotos para adultos (0.6 y 0.85) |
| `NSFW_INACTIVIDAD_MS`, `NSFW_TIMEOUT_MS` | Opcionales. Ms sin fotos antes de apagar el proceso del filtro (120000) y tiempo máximo por foto (30000) |
| `DATABASE_SSL` | Opcional, solo para una base local: `false` desactiva el SSL. Por defecto se usa SSL estricto |

### App Android

1. Abrir la carpeta del proyecto con Android Studio y esperar el *Sync* de Gradle.
2. Elegir la variante de compilación (*Build Variants*):

| Variante | Servidor al que se conecta |
|---|---|
| `emulador` | Servidor local del PC (`http://10.0.2.2:3000/`) |
| `celular` | El servidor en la nube. Para usar uno local, poner `aruy.baseUrl=http://IP-DEL-PC:3000/` en `local.properties` |
| `produccion` | El servidor en la nube (HTTPS obligatorio). Se puede cambiar con `aruy.prodUrl` en `local.properties` |
| `github` | El servidor en la nube. Es el APK que se publica en GitHub Releases: se instala como "Aruy (APK)" (`applicationIdSuffix` `.apk`) y no pisa la versión de Play |

3. Para generar un APK que sirva en cualquier celular y emulador (todos los procesadores):
```
.\gradlew.bat assembleCelularDebug
```
El archivo queda en `app\build\outputs\apk\celular\debug\app-celular-debug.apk`. (El APK que genera el botón *Run* de Android Studio solo sirve para el celular conectado.)

4. Para el APK de GitHub Releases: `.\gradlew.bat assembleGithubRelease` (necesita `keystore.properties`). El archivo queda en `app\build\outputs\apk\github\release\`; al publicarlo en el release se sube con el nombre `aruy.apk`, para que el enlace de "Descargar" no cambie.

5. Para publicar en Play: copiar `keystore.properties.example` como `keystore.properties` (no se sube) y generar el AAB firmado con la variante `produccion`.

### Pruebas

- **Servidor:** `npm test` en `arruy-backend` (101 pruebas: 100 pasan y una se omite a propósito. Cubren límites por cuenta, memoria de imágenes, sesión de 30 días, cuenta única, calificaciones, registro con mayoría de edad, solicitudes (enviar, responder, privacidad del teléfono), renovación de la sesión, mantenimiento de Supabase, apagado ordenado, oficios, panel de administración y filtro de fotos).
- **App:** `.\gradlew.bat testCelularDebugUnitTest` (288 pruebas unitarias: validación de fotos, casos de uso con repositorios falsos, fecha de nacimiento y su máscara, caché del catálogo, foto de perfil y más). La prueba instrumentada de la migración de Room (`MigracionTest`) necesita un emulador o celular: `.\gradlew.bat connectedCelularDebugAndroidTest`. `MigracionTest` (Room 2→3, 3→4 y 2→4) pasó en el emulador.

## API principal

Todo lo marcado con *token* necesita el encabezado `Authorization: Bearer <token>` (se obtiene en `/auth/login` o `/auth/registro`). Detalle completo y pruebas en `/docs`.

| Método y ruta | Qué hace |
|---|---|
| `GET /health` | Estado del servidor |
| `POST /auth/registro`, `POST /auth/login` | Crear cuenta e iniciar sesión |
| `POST /auth/olvide`, `POST /auth/restablecer` | Pedir el código por correo y poner una contraseña nueva |
| `GET /usuarios/yo` · `PATCH` · `DELETE` (token) | Mis datos, editarlos o eliminar mi cuenta |
| `POST /usuarios/yo/foto` (token) | Foto de perfil (el servidor la deja en WebP de 512 px) |
| `GET /perfiles/{id}` | Perfil público de un prestador |
| `GET/PATCH /perfiles/yo` (token) | Mi perfil de prestador (campo `oficios`, de 1 a 3) |
| `POST /perfiles/activar` (token) | "Quiero ofrecer servicios" con la misma cuenta |
| `GET /servicios`, `GET /servicios/{id}` | Catálogo (público). Incluye `categoria_otro` cuando la categoría es Otros |
| `POST/PATCH/DELETE /servicios` (token) | Publicar, editar y borrar mis servicios (`categoria_otro` obligatorio si la categoría es `OTROS`) |
| `GET/POST /servicios/{id}/fotos`, `DELETE /fotos/{id}` | Portafolio de fotos |
| `GET /calificaciones`, `POST /calificaciones` (token) | Opiniones (no se puede calificar el propio perfil) |
| `GET /admin/resumen` (token de ADMIN) | Registros, uso de la base de datos, fotos y memoria, con alertas |
| `GET /admin/usuarios` (token de ADMIN) | Nombre, rol y fechas de los usuarios (sin correo ni teléfono) |
| `POST /suscripciones`, `GET /suscripciones/mia`, `PATCH /suscripciones/{id}/cancelar` | Aruy Pro (simulado) |

## Seguridad y privacidad

- Solo se registran **mayores de 18 años** (la app y el servidor lo comprueban).
- Contraseñas con `bcrypt`; sesiones con JWT (30 días); el rol viaja dentro del token.
- Límites de velocidad por cuenta, por usuario y por red (en una misma red muchas personas no se bloquean entre sí).
- Las fotos se convierten a WebP, se les quita la información de ubicación (EXIF) y no pasan de 500 KB.
- La clave secreta de Supabase solo existe en el servidor; la app nunca la ve.
- Al eliminar la cuenta se borran los datos y las fotos.
- **Teléfonos:** en la app el teléfono del prestador no aparece en el catálogo ni en su perfil. El contratante lo ve solo cuando el prestador comparte su WhatsApp en el chat de una solicitud; el prestador ve el del contratante cuando la solicitud está aceptada.
- **Pendiente en el servidor:** `GET /perfiles/{id}` es público y todavía devuelve el teléfono del prestador; falta quitarlo de esa respuesta.

## Despliegue

- **Render** (plan gratis): servicio web de Node con *Root Directory* `arruy-backend`, *Build* `npm install`, *Start* `node index.js`, *Health Check* `/health`, rama `develop`, y las variables de arriba. Después de fusionar en `develop`, poner `ADMIN_EMAILS` con el correo del técnico y volver a desplegar; el servidor aplica solo los cambios de esquema (aditivos) al arrancar. En el plan gratis el servicio se duerme tras 15 minutos sin uso; un monitor de UptimeRobot lo consulta cada 5 minutos para mantenerlo despierto.
- **Neon** y **Supabase** (planes gratis). Supabase pausa los proyectos con poca actividad: el servidor le hace una consulta al arrancar y cada 12 horas, y además conviene entrar al panel de vez en cuando.

## Limitaciones conocidas

- **Recuperar la contraseña** funciona con un código de 6 dígitos que vence en 15 minutos (`/auth/olvide` y `/auth/restablecer`). El servidor lo envía por correo con SMTP de Gmail solo si tiene `SMTP_USER` y `SMTP_PASS`; sin esas variables no se manda ningún correo.
- Las notificaciones llegan con un retraso de hasta ~15 minutos (no son *push* en tiempo real: eso pediría Firebase).
- La validación de fotos es un filtro de confianza, no una verificación del trabajo.
- Las suscripciones de Aruy Pro son simuladas.

## Flujo de trabajo

El desarrollo se hace en la rama `develop` mediante *pull requests* revisados por el equipo. La rama `main` recibe `develop` cuando el proyecto está listo para publicarse, y cada versión se marca con un *release* (por ejemplo `v1.0.0`).

## Licencia y uso de IA

Licencia MIT (ver `LICENSE`). El uso de inteligencia artificial en este proyecto está declarado en `USO_IA.md`, y los prompts en `docs/prompts`.
