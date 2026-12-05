# Demo de la defensa de tesis — Diseño

Fecha: 2026-12-05 · Defensa: semana del 2026-12-07 · Presenta: Luca (solo) · Duración: 20–30 min

## 1. Intención

La defensa de Harmos incluye una demo en vivo. La demo tiene que mostrar al jurado (3 jueces, ingenieros del ITBA) que la aplicación desplegada resuelve el problema del informe: centralizar pacientes, terapeutas, horarios, informes y comunicación interna de Harmos Asociación Civil, con control de acceso por roles.

Se cuenta como **una historia: "llega un paciente nuevo a Harmos"**. Cada módulo aparece porque la historia lo necesita, y las notificaciones y los permisos se ven funcionando en lugar de explicarse. El cierre: los jueces entran desde sus propios celulares y reciben en vivo un anuncio publicado desde la laptop.

## 2. Objetivos, no-objetivos y anti-objetivos

**Objetivos**
- Mostrar todos los módulos del informe: anuncios, pacientes, horarios, informes, administración (usuarios y especialidades), notificaciones in-app y por mail, recuperación de contraseña y diseño responsive.
- Mostrar que la seguridad está en el backend y no solo en la interfaz: al menos un rechazo 403 del servidor, visible.
- Datos creíbles en castellano y sin pantallas vacías, también para las cuentas de los jueces.
- Poder volver al estado inicial en un minuto, para ensayar varias veces y dejarlo listo antes de la defensa.
- Guion escrito que Luca pueda seguir paso a paso, con qué decir, qué hacer clic, qué tipear y qué hacer si algo falla.

**No-objetivos**
- Funcionalidades nuevas. Solo se arreglan los 4 bugs de §6, se cierran los permisos de §6.2 y se mergea la rama web de §6.3.
- Arreglar los demás bugs conocidos: el guion los esquiva (§7.4).
- Mostrar código, la arquitectura o los diagramas: van en la parte de diapositivas de la defensa, no en la demo.

**Anti-objetivos** (cosas que la harían fracasar aunque todo funcione)
- Que el jurado vea texto en inglés, un 404, un detalle vacío o una pantalla en blanco en el recorrido.
- Que los datos de la demo se borren solos antes de la defensa (hoy pasa en cada reinicio de Heroku).
- Usar datos clínicos reales de pacientes (son menores de edad) en cualquier parte de la demo.
- Que los jueces, desde sus celulares, puedan romper datos en plena defensa.

## 3. Restricciones

- **Entorno: producción en Heroku** (web `https://harmos-web-v2-72c3ed0dc563.herokuapp.com/`, API `harmos-api-v2`). Es lo que cita el informe.
- La sesión (JWT) vence a los **30 minutos**, sin refresco. Pasado ese tiempo, cualquier respuesta 401 desloguea al usuario.
- Las notificaciones se consultan cada **2 minutos** (polling). También se recargan al navegar entre secciones o al recargar la página.
- Los admins no tienen especialidad, por lo que **no reciben** notificaciones de anuncios.
- El calendario muestra solo de lunes a viernes, de 08:00 a 20:00.
- Los dynos son Basic (no se duermen por inactividad), pero Heroku los reinicia una vez por día.
- Los mails a `@harmos.example.com` no llegan a ningún lado. Para el mail de recuperación de contraseña hace falta una dirección real.
- Archivos de informes: obligatorios, entre 1 KB y 25 MB, con extensión y tipo MIME coherentes (pdf, doc(x), xls(x), ppt(x), txt, jpg, png).
- Contraseñas creadas desde la web: al menos 8 caracteres (el backend lo exige aunque el formulario acepte 6). El formulario de reseteo además pide mayúscula, minúscula y dígito.
- Queda una semana. Todo cambio de código tiene que ser chico y ensayarse completo en Heroku varios días antes.

## 4. Enfoques considerados

**Dónde corre la demo**
- A. Heroku (elegido): es lo que dice el informe y lo más convincente. Exige apagar la recarga automática y cargar los datos ahí.
- B. Local: control total, pero no muestra el despliegue y igual necesita Cloudinary y SMTP.
- C. Heroku más local como respaldo: descartado por Luca. Ver §9 para el plan de contingencia sin entorno local.

**Estructura de la demo**
- 1. Historia "llega un paciente nuevo" (elegida): más fácil de seguir y luce los permisos y las notificaciones. Exige ensayar los cambios de usuario.
- 2. Recorrido por módulos en el orden del informe: seguro pero repetitivo, y las notificaciones y permisos quedan sueltos.

**Cómo se cargan los datos**
- A. Reemplazar `DataInitializer` por una carga fija para la demo, activable por variable de entorno (elegido): un comando para volver a cero, los datos quedan versionados en git.
- B. Script que carga todo vía la API: pasa por la lógica real, pero no hay forma limpia de borrar (los borrados de usuarios y pacientes fallan por claves foráneas).
- C. Restaurar un dump de una base local: opaco, hay que sincronizar Cloudinary aparte, y la base local es Postgres 9.6.

## 5. Cambios de configuración (harmos-api)

En `src/main/resources/application.properties`:
- `app.database.repopulate=${REPOPULATE:false}`: la carga corre solo si en Heroku está `REPOPULATE=true`.
- `spring.jpa.hibernate.ddl-auto=update` (hoy `create`): un reinicio ya no borra el esquema. La carga misma limpia las tablas antes de insertar (como hoy hace `clearDatabase()`).
- Default de `app.frontend.url` a `https://harmos-web-v2-72c3ed0dc563.herokuapp.com` (hoy apunta a `harmos-web-0d62e723abba`). Igual hay que confirmar que `FRONTEND_URL` esté seteada en Heroku (§8).

**Procedimiento para volver a cero:** `heroku config:set REPOPULATE=true` → reinicio → verificar → `heroku config:set REPOPULATE=false` (este último también reinicia, pero ya no carga nada). El constructor puede proponer algo más cómodo (por ejemplo un script) siempre que no deje la recarga encendida.

## 6. Cambios de código

### 6.1 Bugs a arreglar (están en el recorrido)

| # | Repo | Dónde | Bug | Arreglo esperado |
|---|---|---|---|---|
| 1 | web | `src/components/Scheduler/Scheduler.js` ~L504 | El turno recién creado muestra paciente y horario vacíos al abrirlo, y su título tiene otro formato | Que el evento nuevo quede igual a los cargados del servidor (por ejemplo, volver a pedir los horarios después de crear) |
| 2 | api | `services/AsyncNotificationService.kt` L47 | Notificación "New announcement: …" en inglés | "Nuevo anuncio: …", igual que la carga y el asunto del mail |
| 3 | api | `services/AsyncNotificationService.kt` L102 y L120 | El link de los mails de informes apunta a `/reports/{id}`, que no existe en la web (404) | Apuntar a `/reports` (la web no tiene ruta de detalle) |
| 4 | web | `src/components/AdminPanel/AdminPanel.js` L12 | `const [setLoading] = useState(true)` → error "setLoading is not a function" en consola | `const [, setLoading] = useState(true)` o quitar el estado si no se usa |

Hay que verificar cada uno en el ensayo en Heroku, no solo con tests.

### 6.2 Permisos que el informe marca como Admin y el backend no exige (decisión de Luca: cerrarlos)

La tabla de §4.6.6 del informe dice Admin, pero hoy cualquier usuario logueado puede:
- `POST /announcements` (crear anuncios; además dispara mails)
- `PUT /specialties/{id}` y `DELETE /specialties/{id}`
- `POST /users/{userId}/specialties/{specialtyId}`
- `POST /users/create-reset-token`

Se cierran en `SecurityConfiguration.kt` (o con chequeos en el controlador, a criterio del constructor), con tests que verifiquen 403 para un terapeuta y éxito para un admin. Hay que revisar que la web no use ninguno de estos endpoints con un usuario no admin (por ejemplo, editar o borrar un anuncio propio sigue siendo del autor o admin vía `PUT`/`DELETE`, que ya están controlados). La subida y el borrado de archivos de anuncios (`POST`/`DELETE /announcements/{id}/files`) quedan como están salvo que el constructor encuentre que se puede cerrar sin romper el flujo de creación.

### 6.3 Rama web `feat/patient-admin-permissions` (decisión de Luca: mergearla primero)

El commit 6433c5f (unas 420 líneas) alinea la web con el backend del PR #12, que ya está en api `main`: "Mis pacientes" y el selector de pacientes de informes filtran por `doctorId`, los terapeutas no ven controles de edición de pacientes, y los 403 muestran mensajes legibles. Se mergea a `main` de harmos-web antes de empezar, y los arreglos de §6.1 se hacen sobre ese `main`.

## 7. Datos de la demo

### 7.1 Reglas generales

- Todo en castellano, con nombres argentinos inventados. **Nada de datos clínicos reales.** Los archivos en `src/main/resources/informes de prueba/` tienen nombres de personas y podrían ser reales: no se usan. Se generan archivos de informes ficticios nuevos.
- Fijos y deterministas: sin `Random`. Cada carga produce exactamente lo mismo.
- Coherentes con las reglas del sistema: cada turno une a un terapeuta con un paciente que tiene asignado, cada informe lo escribe un terapeuta asignado al paciente y de la especialidad del informe, y no hay turnos superpuestos para un mismo terapeuta.
- Fechas relativas a "ahora" (anuncios e informes repartidos en las últimas semanas), así la demo se ve actual el día que sea.
- Los archivos (imágenes y PDF de anuncios, archivos de informes) viven en el repo (por ejemplo `src/main/resources/demo/`) y la carga los sube a Cloudinary. Si Cloudinary falla durante la carga, la carga sigue y registra el error (no debe impedir que arranque la API).

### 7.2 Contenido

**Especialidades (5):** Terapia Ocupacional, Fonoaudiología, Kinesiología, Psicología, Psicopedagogía. Solo nombre: la entidad `Specialty` no tiene campo de descripción.

**Usuarios** (todos `@harmos.example.com`):

| Cuenta | Rol | Especialidad | Clave | Para qué |
|---|---|---|---|---|
| `admin1` | Administrador | — | `password` | La cuenta del informe (§4.8 y §6.1). Con nombre real-ish (por ejemplo "Laura Méndez", directora) |
| 8 terapeutas | Terapeuta | Repartidos entre las 5 especialidades, al menos 1 por especialidad | `password` | Equipo de Harmos. Uno de ellos es la **coterapeuta** del paso 8 (Fonoaudiología) |
| `jurado1`, `jurado2`, `jurado3` | Terapeuta | Psicopedagogía (los tres) | Una clave simple común, por ejemplo `harmos2026` | Cuentas de los jueces para el cierre |

**Pacientes (~15):** estados variados (mayoría Activo, algunos Pendiente, Dado de alta, Derivado, Inactivo) para que los filtros muestren resultados. Cada uno con 1–3 terapeutas de especialidades distintas. Cada juez tiene 3–4 pacientes asignados. La coterapeuta queda libre los horarios que se van a usar en vivo en el paso 4.

**Horarios (~25–30):** repartidos de lunes a viernes entre 08:00 y 20:00, de 45 a 60 minutos. Que la grilla se vea llena pero legible. Cada juez tiene al menos 3 turnos.

**Anuncios (5–6):** institucionales y creíbles (reunión de equipo, capacitación, cambio de horario de la sede, recordatorio de entrega de informes trimestrales a obras sociales, protocolo nuevo). Algunos para todas las especialidades y otros dirigidos a una sola. Al menos uno con imagen y otro con PDF adjunto.

**Informes (~8):** distribuidos entre varios pacientes, especialidades y autores, incluido al menos uno de cada juez. Títulos tipo "Informe trimestral — Fonoaudiología — Oct 2026". Archivos PDF y DOCX ficticios.

**Notificaciones:** cada terapeuta y cada juez con 2–4 notificaciones en castellano (anuncios e informes), algunas leídas y otras no, para que la campana muestre un contador.

### 7.3 Kit para la demo en vivo (archivos en la laptop)

Una carpeta con lo que se sube en vivo: la imagen y el PDF del anuncio del paso 5, y el archivo del informe del paso 7. También el texto a pegar en cada formulario (títulos, contenido), para no tipear en vivo.

### 7.4 Qué esquiva el guion

- Editar usuarios (abre con nombre y apellido vacíos).
- Editar la especialidad de un anuncio (el selector aparece vacío).
- Borrar usuarios o pacientes de la carga inicial (probablemente error 500 por claves foráneas). Solo se borra lo creado en vivo o algo pensado para borrar.
- Usar el clic en la notificación de un informe para navegar (no tiene link; solo se marca como leída).

## 8. Verificaciones previas en Heroku y quién hace qué

**Reparto:** el constructor prepara las ramas y los PRs en los dos repos. Luca mergea. El CLI de Heroku queda logueado en esta máquina: el constructor averigua cómo se despliega cada app, verifica las variables, maneja `REPOPULATE` y revisa los logs. El ensayo completo lo hace Luca (necesita su mail real y los celulares), con el constructor mirando logs.

**Casilla de mail en pantalla (decisión del constructor):** la que se muestra en el paso 6 es la casilla personal de Luca, no la cuenta que envía (`MAIL_USERNAME`). Los mails a `@harmos.example.com` rebotan hacia la cuenta que envía, y esos rebotes no deben verse en el proyector.


- Variables seteadas en la API: `FRONTEND_URL` (la URL v2 de la web), `JWT_SECRET`, `CLOUDINARY_*`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `JDBC_DATABASE_URL`. **Estado al 2026-12-05:** todas presentes salvo `MAIL_USERNAME` y `MAIL_PASSWORD`, así que hoy producción no envía mails. Luca tiene que setearlas (cuenta de Gmail + contraseña de aplicación) desde su terminal; son secretos y no pasan por el chat.
- Despliegue: ambas apps se despliegan con `git push` al git de Heroku (releases "Deploy <sha>"), sin integración con GitHub. La web en producción corre el commit 79b9ed95, que no existe en el repo local: se reemplaza al desplegar `main`.
- La web de producción apunta a la API v2 (`.env.production`).
- Que nadie de Harmos use hoy producción con datos reales. Hoy cada reinicio ya borra todo, así que se asume que no.
- Cómo se despliega (manual o desde `main`) y que los arreglos estén desplegados en los dos repos.

## 9. Guion

Tres ventanas de navegador, con sesiones independientes:
1. **Admin** (Chrome normal).
2. **Terapeuta nueva** (incógnito).
3. **Coterapeuta** (otro perfil o Edge).

Además, el mail real de Luca abierto en una pestaña o en su celular. Login en cada ventana recién cuando se usa, por el vencimiento de 30 minutos.

| # | Min | Ventana | Qué pasa | Qué muestra |
|---|---|---|---|---|
| 1 | 2 | Admin | Contexto: el problema de Harmos. Login como `admin1`. Tablero de anuncios, abrir uno con imagen y PDF | Login, anuncios, adjuntos |
| 2 | 3 | Admin | Panel de administración: lista y filtros de usuarios. Crear la terapeuta nueva (Psicología) con el mail real de Luca y una clave temporal. Crear una especialidad de prueba y borrarla | Admin de usuarios y especialidades |
| 3 | 4 | Admin | Pacientes: filtros por nombre, terapeuta, especialidad y estado. Crear el paciente nuevo, asignar la terapeuta nueva y la coterapeuta. Ver el detalle | Módulo de pacientes |
| 4 | 3 | Admin | Horarios: filtros por terapeuta y paciente. Crear dos turnos semanales del paciente nuevo (uno con cada terapeuta). Abrir el detalle de uno | Módulo de horarios (bug 1 arreglado) |
| 5 | 3 | Admin | Publicar un anuncio para Psicología con imagen y PDF ("Bienvenida a …") | Anuncios dirigidos, adjuntos, mail y notificación asíncronos |
| 6 | 3 | Terapeuta nueva | "Olvidé mi contraseña" → mail real → link → nueva clave (checklist de seguridad) → login | Recuperación por mail, token de un solo uso |
| 7 | 5 | Terapeuta nueva | Campana: la notificación del anuncio. Perfil y "Mis pacientes". Su agenda filtrada. Crear un informe para el paciente nuevo. Intentar una acción no permitida y mostrar el 403 del servidor | Notificaciones, permisos en la interfaz y en el backend |
| 8 | 3 | Coterapeuta, después Admin | La coterapeuta ve la notificación del informe, lo abre y lo descarga. El admin lo corrige (edita). La terapeuta nueva recarga y ve la notificación de la edición; le llega el mail | Notificaciones de informes, corrección por el responsable |
| 9 | 3 | Jueces y Admin | QR en pantalla con la URL y las credenciales `jurado1-3`. Los jueces entran desde sus celulares y recorren su agenda y sus pacientes. Luca publica desde Admin un anuncio para Psicopedagogía; los jueces tocan "Anuncios" o recargan y ven la notificación | Responsive en dispositivos reales, notificaciones en vivo |

Total aproximado: 29 minutos. Si hace falta recortar, se acortan los pasos 2 y 3.

**Momento técnico (paso 7):** la forma preferida es desde la propia interfaz. Por ejemplo, crear un informe para su paciente pero eligiendo una especialidad que no es la suya: el servidor responde 403 "El doctor no tiene esta especialidad". Hay que verificar en el ensayo que la web muestre ese mensaje de forma legible. Si no, se hace con un pedido ya preparado en Postman (o en las herramientas del navegador) con el token de la terapeuta.

**Contingencias:**
- Sesión vencida: volver a loguearse; queda como algo natural ("vuelvo a la cuenta de la directora").
- Una notificación que no aparece: navegar a otra sección o recargar.
- El mail no llega: seguir con la clave temporal y mostrar el mail después si llega.
- El wifi de los jueces falla: mostrar la vista mobile en el proyector con el modo dispositivo de Chrome.
- Primer pedido lento: abrir la web y la API 5 minutos antes.
- Heroku caído: capturas o video de un ensayo completo, grabado durante la semana.

## 10. Entregables

1. Rama nueva desde `main` en cada repo (en la web, después de mergear §6.3) con los cambios de §5 y §6, y un PR por repo.
2. `DataInitializer` reescrito con la carga de §7, más los archivos de demo en `src/main/resources/demo/`.
3. El kit de §7.3.
4. El guion detallado para Luca (por ejemplo `docs/demo/guion-defensa.md`): por paso, qué decir, qué hacer clic, qué tipear o pegar, qué se espera ver, y la contingencia. Más un checklist del día de la defensa (verificaciones de §8, volver a cero, precalentar Heroku, ventanas abiertas, QR).
5. La diapositiva o imagen con el QR y las credenciales de los jueces.
6. Un ensayo completo en Heroku que valide todo lo anterior, con lo encontrado corregido en el guion.

## 11. Lo que queda a criterio del constructor

- Nombres, textos y archivos concretos de la carga, dentro de las reglas de §7.
- Cómo crear archivos ficticios (DOCX y PDF) y cómo subirlos a Cloudinary desde la carga (por ejemplo, una implementación mínima de `MultipartFile` sobre los bytes del recurso).
- El arreglo exacto de cada bug de §6.
- Si se agregan tests a la carga (por ejemplo, que respete las reglas de coherencia) y cómo.
