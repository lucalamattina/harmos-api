# Demo de la defensa — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dejar producción (Heroku) lista para la demo en vivo de la defensa: datos de demo fijos y recargables, 4 bugs del recorrido arreglados, permisos admin cerrados en el backend, y el guion y el kit para Luca.

**Architecture:** En harmos-api, la carga aleatoria de `DataInitializer` se reemplaza por un catálogo de datos puro (`DemoData`, testeable sin base) más un persistidor (`DataInitializer`) que lo guarda y sube los archivos de demo a Cloudinary mediante `DemoAssetUploader`. La recarga se activa solo con `REPOPULATE=true`. Los permisos se cierran en `SecurityConfiguration`. En harmos-web se arreglan el Scheduler y el AdminPanel sobre la rama de permisos ya existente.

**Tech Stack:** Kotlin 1.x + Spring Boot 2.7.5 (Java 17, Gradle, JUnit 5, Mockito, MockMvc, H2 en tests), React 18 (CRA 5, Jest + React Testing Library), Heroku (git push deploy), Cloudinary.

**Spec:** `docs/superpowers/specs/2026-12-05-demo-defensa-design.md`

## Global Constraints

- Ramas: api `feat/demo-defensa` desde `origin/main` (ec8483e). Web `fix/demo-defensa` desde `feat/patient-admin-permissions` (6433c5f).
- Commits sin líneas `Co-Authored-By` ni atribución a Claude (preferencia de Luca).
- No hay `gh` CLI: el constructor hace push de las ramas; Luca abre y mergea los PRs en GitHub.
- Todo texto visible en castellano. Nombres argentinos inventados; **ningún archivo de `src/main/resources/informes de prueba/` se usa ni se copia.**
- Dominio de cuentas sembradas: `@harmos.example.com`. `admin1@harmos.example.com` / `password` (rol solo `ADMINISTRATOR`). Terapeutas: clave `password`. Jueces `jurado1..3`: clave `harmos2026`, rol `DOCTOR`, especialidad Psicopedagogía.
- Especialidades exactas: `Terapia Ocupacional`, `Fonoaudiología`, `Kinesiología`, `Psicología`, `Psicopedagogía`.
- Horarios: solo `MONDAY`..`FRIDAY`, entre 08:00 y 20:00, duración 45 o 60 min.
- La carga no puede impedir que arranque la API: errores de Cloudinary se registran y se sigue.
- Secretos (`MAIL_PASSWORD`, etc.) nunca se escriben en archivos del repo ni en el chat.
- Apps de Heroku: `harmos-api-v2` (https://harmos-api-v2-ed4e6e808afe.herokuapp.com), `harmos-web-v2` (https://harmos-web-v2-72c3ed0dc563.herokuapp.com). El CLI ya está logueado como Luca.

## Review Focus

1. **Recargar sobre una base con datos** (segundo `REPOPULATE=true` seguido): tiene que funcionar sin errores de claves foráneas y dejar exactamente los mismos conteos. → Task 5, paso de verificación doble.
2. **Cloudinary caído o con credenciales inválidas durante la carga**: la API arranca igual; no se crean informes con `fileUrl` vacío ni notificaciones que apunten a informes inexistentes. → Task 4 (test del uploader) y Task 5 (test del persistidor con uploader que devuelve null).
3. **Reinicio del dyno sin `REPOPULATE`**: los datos siguen ahí (`ddl-auto=update`). → Task 8, paso de reinicio.
4. **Un juez (rol DOCTOR) llamando directo a la API** en endpoints marcados Admin en el informe: 403. → Task 2.
5. **Repetir el paso 2 del guion sin volver a cero** (crear de nuevo el usuario con el mail real de Luca da 400 "ya existe"): el checklist del día exige la recarga. → Task 9.

---

### Task 1: Configuración y textos de notificaciones (api)

**Files:**
- Modify: `src/main/resources/application.properties` (líneas 6, 30, 36)
- Modify: `src/main/kotlin/ar/edu/itba/harmos/services/AsyncNotificationService.kt:47,102,120`
- Test: `src/test/kotlin/ar/edu/itba/harmos/services/AsyncNotificationServiceTest.kt` (nuevo)

**Interfaces:**
- Produces: propiedad `app.database.repopulate` controlada por la variable de entorno `REPOPULATE` (default `false`).

- [ ] **Step 1: Crear la rama**

```bash
git fetch origin && git checkout -b feat/demo-defensa origin/main
```

- [ ] **Step 2: Línea base de tests**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL. Si algo ya falla en `main`, anotarlo y avisar antes de seguir.

- [ ] **Step 3: Escribir tests que fallan** en `AsyncNotificationServiceTest` (Mockito, mismo estilo que `NotificationServiceTest`; `frontendUrl = "https://web.test"`):
  - `announcement notification message is in Spanish`: al procesar un anuncio con título `"Reunión"` para 1 usuario distinto del creador, el `Notification` pasado a `notificationService.createBatch` tiene `message == "Nuevo anuncio: Reunión"`.
  - `report created email links to reports page`: captura el `EmailTemplate` de `emailService.sendBatch` y verifica que contenga `"https://web.test/reports"` y **no** contenga `"https://web.test/reports/"`.
  - `report modified email links to reports page`: igual con `sendEmail` cuando el editor ≠ autor.

- [ ] **Step 4: Ejecutar y ver que fallan**

Run: `./gradlew test --tests "*AsyncNotificationServiceTest*"`
Expected: 3 FAIL (mensaje en inglés, link con `/reports/{id}`).

- [ ] **Step 5: Implementar**
  - L47: `"Nuevo anuncio: ${announcement.title}"`.
  - L102 y L120: `val reportLink = "$frontendUrl/reports"`.
  - `application.properties`: `spring.jpa.hibernate.ddl-auto=update`, `app.database.repopulate=${REPOPULATE:false}`, `app.frontend.url=${FRONTEND_URL:https://harmos-web-v2-72c3ed0dc563.herokuapp.com}`.

- [ ] **Step 6: Ejecutar toda la suite**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add src/main/resources/application.properties src/main/kotlin/ar/edu/itba/harmos/services/AsyncNotificationService.kt src/test/kotlin/ar/edu/itba/harmos/services/AsyncNotificationServiceTest.kt
git commit -m "fix: notificaciones en castellano, links a /reports y recarga de datos por REPOPULATE"
```

---

### Task 2: Cerrar endpoints Admin (api)

**Files:**
- Modify: `src/main/kotlin/ar/edu/itba/harmos/app/config/SecurityConfiguration.kt` (bloque `authorizeRequests`, ~L86-98)
- Test: `src/test/kotlin/ar/edu/itba/harmos/security/AdminOnlyEndpointsSecurityTest.kt` (nuevo)

**Interfaces:**
- Consumes: `SecurityConstants.KEY` (inicializado desde `jwt.secret` del properties de test), `AppUserRole.ADMINISTRATOR.roleName == "ADMINISTRATOR"`, `AppUserRole.DOCTOR.roleName == "DOCTOR"`.

- [ ] **Step 1: Escribir el test que falla**: `@SpringBootTest @AutoConfigureMockMvc` (H2 de tests). Helper `token(roles: List<String>, userId: Long = 999)` que firma con `Jwts.builder().setSubject(userId.toString()).claim("email","t@t.com").claim("roles", roles).signWith(Keys.hmacShaKeyFor(KEY.toByteArray()), SignatureAlgorithm.HS512)` y lo manda como `Authorization: Bearer <jwt>`. Casos parametrizados (`@ParameterizedTest` + `@MethodSource`), con token DOCTOR → `status().isForbidden`:
  - `POST /announcements` body `{"title":"Titulo valido","content":"Contenido valido de prueba","specialties":[]}`
  - `PUT /specialties/1` body `{"name":"X"}`
  - `DELETE /specialties/1`
  - `POST /users/1/specialties/1`
  - `POST /users/create-reset-token?email=a@b.com`

  Y con token ADMINISTRATOR, los mismos pedidos → `status != 403` (`andExpect { assertThat(it.response.status).isNotEqualTo(403) }`; pueden dar 404/400/201 porque la base está vacía).
  Más un caso de no-regresión: token DOCTOR en `PUT /announcements/1` y `DELETE /announcements/1` → `status != 403` por la regla de seguridad (el controlador decide autor/admin y con base vacía devuelve 404).

- [ ] **Step 2: Ejecutar y ver que falla**

Run: `./gradlew test --tests "*AdminOnlyEndpointsSecurityTest*"`
Expected: FAIL en los 5 casos DOCTOR (hoy no son 403).

- [ ] **Step 3: Implementar**: agregar en `SecurityConfiguration`, antes de `.anyRequest()`, `hasAuthority(AppUserRole.ADMINISTRATOR.roleName)` para `POST /announcements`, `PUT /specialties/*`, `DELETE /specialties/*`, `POST /users/*/specialties/*`, `POST /users/create-reset-token`. No tocar `PUT`/`DELETE /announcements/*` ni `/announcements/*/files` (la web los usa para crear y editar; los decide el controlador).

- [ ] **Step 4: Verificar que la web no llama a ninguno de esos endpoints como no-admin**

Run: `grep -rnE "create-reset-token|specialties|announcements" ../harmos-web/src --include=*.js | grep -vE "test|GET|get\("`
Expected: todas las llamadas están en `AdminPanel` o en botones de AnnouncementBoard que solo ve `isAdmin`. Si aparece otro uso, detenerse y reportar.

- [ ] **Step 5: Ejecutar toda la suite**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add src/main/kotlin/ar/edu/itba/harmos/app/config/SecurityConfiguration.kt src/test/kotlin/ar/edu/itba/harmos/security/AdminOnlyEndpointsSecurityTest.kt
git commit -m "fix(security): exigir rol admin en anuncios, especialidades y reset de contraseñas"
```

---

### Task 3: Catálogo de datos de demo (api)

**Files:**
- Create: `src/main/kotlin/ar/edu/itba/harmos/app/config/demo/DemoData.kt`
- Test: `src/test/kotlin/ar/edu/itba/harmos/app/config/demo/DemoDataTest.kt`

**Interfaces:**
- Produces (objeto `DemoData`, sin dependencias de Spring ni JPA; las referencias entre entidades son por clave `String`):

```kotlin
data class DemoUser(val key: String, val email: String, val password: String, val firstName: String,
                    val lastName: String, val phone: String, val specialty: String?, val admin: Boolean)
data class DemoPatient(val key: String, val firstName: String, val lastName: String, val phone: String,
                       val status: PatientStatus, val doctorKeys: List<String>)
data class DemoSchedule(val day: DayOfWeek, val hourFrom: Int, val minuteFrom: Int, val hourTo: Int,
                        val minuteTo: Int, val doctorKey: String, val patientKey: String)
data class DemoAnnouncement(val key: String, val title: String, val content: String, val daysAgo: Long,
                            val authorKey: String, val specialties: List<String>,
                            val imageResources: List<String>, val fileResources: List<String>)
data class DemoReport(val key: String, val title: String, val patientKey: String, val authorKey: String,
                      val specialty: String, val daysAgo: Long, val fileResource: String)
data class DemoNotification(val userKey: String, val message: String, val read: Boolean, val daysAgo: Long,
                            val announcementKey: String? = null, val reportKey: String? = null)

object DemoData {
    val specialties: List<String>
    val users: List<DemoUser>
    val patients: List<DemoPatient>
    val schedules: List<DemoSchedule>
    val announcements: List<DemoAnnouncement>
    val reports: List<DemoReport>
    val notifications: List<DemoNotification>
}
```

  Los `*Resource` son rutas de classpath bajo `demo/` (por ejemplo `"demo/anuncios/capacitacion.pdf"`), creadas en Task 4.

- [ ] **Step 1: Escribir los tests de coherencia** en `DemoDataTest` (JUnit puro):
  - `specialties are exactly the five agreed names`: igual a la lista de Global Constraints, en ese orden.
  - `emails are unique and use the demo domain`.
  - `admin1 exists, is admin, has no specialty and password "password"`.
  - `there are 8 therapists and at least one per specialty` (usuarios no admin y no `jurado*`).
  - `there is a Fonoaudiologia therapist keyed "coterapeuta"`.
  - `three jurors with password harmos2026, DOCTOR, Psicopedagogia`.
  - `about 15 patients covering all five PatientStatus values` (14..16).
  - `every patient has 1 to 3 doctors with distinct specialties, all non-admin`.
  - `each juror has 3 to 4 patients and at least 3 schedules`.
  - `schedules are weekdays between 08 00 and 20 00 lasting 45 or 60 minutes` (25..30 en total).
  - `every schedule links a doctor to a patient assigned to them`.
  - `no doctor has overlapping schedules`.
  - `announcements are 5 or 6, at least one with image and one with file, at least one targeted and one for all` (`specialties` vacía = todas).
  - `reports are about 8, each author assigned to the patient and of the report specialty`, y `each juror authored at least one report`.
  - `every therapist and juror has 2 to 4 notifications, at least one unread`, y toda `announcementKey`/`reportKey` existe.
  - `every resource path exists on the classpath` (usa `javaClass.classLoader.getResource`; este test pasa recién después de Task 4: marcarlo `@Disabled("Task 4")` hasta entonces).

- [ ] **Step 2: Ejecutar y ver que falla**

Run: `./gradlew test --tests "*DemoDataTest*"`
Expected: no compila / FAIL (no existe `DemoData`).

- [ ] **Step 3: Implementar `DemoData`** cumpliendo §7 del spec: anuncios institucionales creíbles (reunión de equipo, capacitación, cambio de horario de la sede, entrega de informes trimestrales a obras sociales, protocolo nuevo), informes tipo `"Informe trimestral — Fonoaudiología — Oct 2026"`, notificaciones en castellano (`"Nuevo anuncio: …"`, `"Nuevo informe de <autor> para <paciente>"`, `"Bienvenido/a a Harmos"`). La coterapeuta no tiene turnos los martes y jueves de 10:00 a 12:00 (huecos para el paso 4 del guion).

- [ ] **Step 4: Ejecutar y ver que pasa**

Run: `./gradlew test --tests "*DemoDataTest*"`
Expected: PASS (1 test deshabilitado).

- [ ] **Step 5: Commit**

```bash
git add src/main/kotlin/ar/edu/itba/harmos/app/config/demo/DemoData.kt src/test/kotlin/ar/edu/itba/harmos/app/config/demo/DemoDataTest.kt
git commit -m "feat(demo): catálogo fijo de datos para la demo de la defensa"
```

---

### Task 4: Archivos de demo y subida a Cloudinary (api)

**Files:**
- Create: `src/main/resources/demo/**` (imágenes PNG/JPG, PDF y DOCX ficticios, cada uno entre 1 KB y 2 MB)
- Create: `src/main/kotlin/ar/edu/itba/harmos/app/config/demo/DemoAssetUploader.kt`
- Test: `src/test/kotlin/ar/edu/itba/harmos/app/config/demo/DemoAssetUploaderTest.kt`

**Interfaces:**
- Consumes: `CloudinaryService.uploadImage(file: MultipartFile, folder: String): String`, `CloudinaryService.uploadDocument(file: MultipartFile, folder: String): String`; rutas de `DemoData`.
- Produces:

```kotlin
@Component
class DemoAssetUploader(private val cloudinaryService: CloudinaryService) {
    /** Sube un recurso de classpath. Devuelve la URL, o null si el recurso no existe o la subida falla (logueado). */
    fun uploadImage(resourcePath: String, folder: String): String?
    fun uploadDocument(resourcePath: String, folder: String): String?
}
```

  Internamente envuelve los bytes en una implementación mínima y privada de `MultipartFile` (nombre original = último segmento de la ruta, content type por extensión: pdf, docx, png, jpg). Carpetas: `"announcements"` y `"reports"`, igual que la app.

- [ ] **Step 1: Generar los archivos ficticios** con un script en el scratchpad (no en el repo). PyMuPDF (`fitz`), `python-docx` y `PIL` están instalados. Contenido: membrete "Harmos Asociación Civil", paciente y profesional inventados que coincidan con `DemoData`, texto clínico genérico. Uno o dos archivos por anuncio con adjuntos, uno por informe (se pueden reutilizar entre informes).

- [ ] **Step 2: Habilitar el test de recursos de `DemoDataTest`** (quitar el `@Disabled`).

- [ ] **Step 3: Escribir tests que fallan** en `DemoAssetUploaderTest` (Mockito sobre `CloudinaryService`):
  - `uploadDocument passes original filename and pdf content type`: con `demo/...pdf` real, captura el `MultipartFile` y verifica `originalFilename` y `contentType == "application/pdf"`; devuelve la URL del mock.
  - `returns null when the resource does not exist`.
  - `returns null and does not throw when cloudinary fails`: el mock lanza `RuntimeException`.

- [ ] **Step 4: Ejecutar y ver que fallan**

Run: `./gradlew test --tests "*DemoAssetUploaderTest*" --tests "*DemoDataTest*"`
Expected: FAIL (no existe la clase).

- [ ] **Step 5: Implementar `DemoAssetUploader`.**

- [ ] **Step 6: Ejecutar y ver que pasa**

Run: `./gradlew test --tests "*DemoAssetUploaderTest*" --tests "*DemoDataTest*"`
Expected: PASS, sin tests deshabilitados.

- [ ] **Step 7: Commit**

```bash
git add src/main/resources/demo src/main/kotlin/ar/edu/itba/harmos/app/config/demo/DemoAssetUploader.kt src/test/kotlin/ar/edu/itba/harmos/app/config/demo/DemoAssetUploaderTest.kt src/test/kotlin/ar/edu/itba/harmos/app/config/demo/DemoDataTest.kt
git commit -m "feat(demo): archivos ficticios y subida a Cloudinary para la carga de demo"
```

---

### Task 5: `DataInitializer` persiste la demo (api)

**Files:**
- Modify (reescribir): `src/main/kotlin/ar/edu/itba/harmos/app/config/DataInitializer.kt`
- Test: `src/test/kotlin/ar/edu/itba/harmos/app/config/DataInitializerTest.kt`

**Interfaces:**
- Consumes: `DemoData` (Task 3), `DemoAssetUploader` (Task 4), los repositorios de `persistence/`, `PasswordEncoder`, `@Value("\${app.database.repopulate:false}")`.
- Produces: `fun seed()` público y `@Transactional` (lo llama `run` cuando `repopulate` es true; los tests lo llaman directo).

- [ ] **Step 1: Escribir tests que fallan**: `@SpringBootTest` sobre H2 con `@MockBean DemoAssetUploader`:
  - `seed persists the catalog`: con el uploader devolviendo `"https://res.test/x"`, después de `seed()`: conteos de specialties, users, patients, schedules, announcements, reports y notifications iguales a los tamaños de `DemoData`; `admin1@harmos.example.com` tiene solo rol `ADMINISTRATOR`; `passwordEncoder.matches("harmos2026", jurado1.password)`.
  - `seed twice leaves the same counts` (Review Focus 1).
  - `reports whose file upload fails are skipped together with their notifications` (Review Focus 2): uploader devuelve `null` para documentos → 0 reports, 0 notificaciones con `reportId`, el resto de los conteos igual; anuncios se crean sin imágenes ni archivos.
  - `announcement and report dates are daysAgo before now` (tolerancia de 1 minuto).

- [ ] **Step 2: Ejecutar y ver que fallan**

Run: `./gradlew test --tests "*DataInitializerTest*"`
Expected: FAIL.

- [ ] **Step 3: Implementar** `seed()`: `clearDatabase()` (mismo orden que hoy) → roles → specialties → users → patients → schedules → announcements (con URLs de `uploadImage`/`uploadDocument`, carpeta `"announcements"`) → reports (`uploadDocument` o `uploadImage` según extensión, carpeta `"reports"`; si devuelve null, se saltea y se loguea) → notifications (resolviendo `announcementKey`/`reportKey` a ids; las que apuntan a un informe salteado se omiten). Borrar `getRandomFirstName`, `getRandomLastName` y todo uso de `Random`. Log INFO al final con los conteos.

- [ ] **Step 4: Ejecutar toda la suite**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Verificación contra Postgres real, dos veces seguidas** (Docker local, `make`):

```bash
export JDBC_DATABASE_URL="jdbc:postgresql://localhost:5432/harmos-db?user=harmos-db-owner&password=<de docker-compose.yml>"
export JWT_SECRET=$(python -c "print('x'*80)") CLOUDINARY_CLOUD_NAME=dummy CLOUDINARY_API_KEY=dummy CLOUDINARY_API_SECRET=dummy REPOPULATE=true
./gradlew bootRun   # esperar el log de conteos, Ctrl+C, repetir una segunda vez
```

Expected: las dos corridas arrancan, loguean los mismos conteos (con 0 informes porque Cloudinary es dummy) y no hay errores de claves foráneas.

- [ ] **Step 6: Commit**

```bash
git add src/main/kotlin/ar/edu/itba/harmos/app/config/DataInitializer.kt src/test/kotlin/ar/edu/itba/harmos/app/config/DataInitializerTest.kt
git commit -m "feat(demo): DataInitializer carga el catálogo de demo en lugar de datos aleatorios"
```

- [ ] **Step 7: Push**

```bash
git push -u origin feat/demo-defensa
```

---

### Task 6: Arreglos del frontend (web)

**Files:**
- Create: `src/components/Scheduler/scheduleEvents.js`
- Test: `src/components/Scheduler/scheduleEvents.test.js`
- Modify: `src/components/Scheduler/Scheduler.js` (~L370-381 y ~L503-509)
- Modify: `src/components/AdminPanel/AdminPanel.js:12`

**Interfaces:**
- Produces:

```js
// Arma el evento del calendario con la misma forma para los horarios cargados y los recién creados.
export function buildCalendarEvent({ id, doctorName, patientName, start, end })
// => { id, title: doctorName, start, end, patientName, scheduleTime: "HH:mm - HH:mm" }
```

- [ ] **Step 1: Crear la rama**

```bash
cd ../harmos-web && git checkout feat/patient-admin-permissions && git pull && git checkout -b fix/demo-defensa
```

- [ ] **Step 2: Escribir el test que falla** en `scheduleEvents.test.js`: `buildCalendarEvent({ id: 7, doctorName: "Ana Pérez", patientName: "Juan Gómez", start: new Date(2026,11,7,10,0), end: new Date(2026,11,7,11,0) })` es igual a `{ id: 7, title: "Ana Pérez", start, end, patientName: "Juan Gómez", scheduleTime: "10:00 - 11:00" }`.

- [ ] **Step 3: Ejecutar y ver que falla**

Run: `CI=true yarn test --watchAll=false src/components/Scheduler`
Expected: FAIL (módulo no existe).

- [ ] **Step 4: Implementar** `buildCalendarEvent` (usa `format` de `date-fns`, como Scheduler). Usarlo en `fetchSchedules` y en el alta, donde `doctorName` sale de `newEvent.selectedDoctor.name` (o `firstName lastName` si `name` no viene) y `patientName` de `selectedPatient.firstName lastName`. En `AdminPanel.js:12`: `const [, setLoading] = useState(true);`.

- [ ] **Step 5: Ejecutar toda la suite y el build**

Run: `CI=true yarn test --watchAll=false && yarn build`
Expected: tests PASS (si `src/App.test.js`, el test por defecto de CRA, ya fallaba en la rama base, anotarlo y no tocarlo) y build sin errores.

- [ ] **Step 6: Commit y push**

```bash
git add src/components/Scheduler src/components/AdminPanel/AdminPanel.js
git commit -m "fix: detalle de turnos recién creados y error de setLoading en el panel admin"
git push -u origin fix/demo-defensa
```

---

### Task 7: Merge y despliegue (Luca + constructor)

**Files:** ninguno.

- [ ] **Step 1 (Luca): mergear en GitHub, en este orden:**
  1. harmos-web: PR `feat/patient-admin-permissions` → `main`.
  2. harmos-web: PR `fix/demo-defensa` → `main`.
  3. harmos-api: PR `feat/demo-defensa` → `main`.

- [ ] **Step 2 (Luca, en su terminal; son secretos):**

```bash
heroku config:set -a harmos-api-v2 MAIL_USERNAME=<cuenta gmail> MAIL_PASSWORD=<contraseña de aplicación>
```

- [ ] **Step 3: Desplegar `main` de cada repo al git de Heroku** (autenticación con `heroku auth:token`, sin diálogos de credenciales):

```bash
cd harmos-api && git checkout main && git pull && git push https://git.heroku.com/harmos-api-v2.git main
cd ../harmos-web && git checkout main && git pull && git push https://git.heroku.com/harmos-web-v2.git main
```

Expected: `heroku releases -a <app> -n 1` muestra `Deploy <sha de main>` en las dos apps.

- [ ] **Step 4: Primera carga**

```bash
heroku config:set -a harmos-api-v2 REPOPULATE=true
heroku logs -a harmos-api-v2 --tail   # esperar el log de conteos, con informes > 0
heroku config:set -a harmos-api-v2 REPOPULATE=false
```

---

### Task 8: Verificación en producción

**Files:** ninguno.

- [ ] **Step 1: Conteos por API**: login con `admin1@harmos.example.com` / `password` contra `https://harmos-api-v2-ed4e6e808afe.herokuapp.com/api/authenticate`; `GET /api/users`, `/api/patients`, `/api/schedules`, `/api/announcements`, `/api/reports/all` coinciden con `DemoData`.
- [ ] **Step 2: Permisos**: con token de `jurado1`, `POST /api/announcements` → 403 y `POST /api/patients` → 403.
- [ ] **Step 3: Archivos**: `GET /api/reports/{id}/file` de un informe devuelve una URL que responde 200.
- [ ] **Step 4: Reinicio sin recarga** (Review Focus 3): `heroku ps:restart -a harmos-api-v2`, repetir el Step 1. Expected: mismos conteos.
- [ ] **Step 5: Mail**: `POST /api/users/forgot-password` con el mail de una cuenta creada a propósito con el mail real de Luca → Luca confirma que llegó y que el link abre `https://harmos-web-v2-72c3ed0dc563.herokuapp.com/reset-password?token=…`. Después volver a cero (Task 7 Step 4) para borrar esa cuenta.
- [ ] **Step 6: Web**: abrir la web en el navegador, loguear como admin1 y `jurado1`, recorrer Anuncios, Pacientes, Horarios, Informes y Perfil sin pantallas vacías ni errores en consola.

---

### Task 9: Guion, kit y QR

**Files:**
- Create: `docs/demo/guion-defensa.md`
- Create: `docs/demo/kit/` (imagen y PDF del anuncio del paso 5, archivo del informe del paso 7, `textos.md` con lo que se pega en cada formulario)
- Create: `docs/demo/qr-jurado.png` (URL de la web; generar con un paquete instalado en el scratchpad, por ejemplo `pip install --target <scratchpad> segno`)

- [ ] **Step 1: Escribir el guion**: por cada paso del §9 del spec, una sección con: minutos, ventana, qué decir (2–4 frases, en primera persona, para Luca), clics exactos, datos a tipear o pegar (los de `DemoData` y `kit/textos.md`, con nombres reales del catálogo), qué tiene que verse, y la contingencia. Incluir el momento técnico del paso 7 (informe con especialidad que no es la suya → 403 "El doctor no tiene esta especialidad").
- [ ] **Step 2: Checklist del día**, al principio del guion: volver a cero (Task 7 Step 4) la noche anterior; verificar con `heroku config -a harmos-api-v2` que `REPOPULATE` no esté en true; abrir web y API 5 minutos antes; tres ventanas preparadas (Chrome normal, incógnito, Edge) sin loguear; casilla personal abierta; kit en el escritorio; diapositiva del QR con `jurado1/2/3@harmos.example.com` y `harmos2026`; video de respaldo.
- [ ] **Step 3: Kit y QR**: generar los archivos y verificar que cumplen tamaño y formatos de §3 del spec.
- [ ] **Step 4: Commit y push** (en la rama `docs/demo-defensa` desde `main`; Luca mergea)

```bash
git checkout main && git pull && git checkout -b docs/demo-defensa
git add docs/demo docs/superpowers
git commit -m "docs: guion, kit y QR para la demo de la defensa"
git push -u origin docs/demo-defensa
```

---

### Task 10: Ensayo completo (Luca, con el constructor mirando logs)

**Files:** `docs/demo/guion-defensa.md` (correcciones).

- [ ] **Step 1:** Volver a cero (Task 7 Step 4).
- [ ] **Step 2:** Luca corre el guion completo con cronómetro y tres celulares (o tres pestañas mobile) para los jueces; el constructor sigue `heroku logs --tail` de la API y anota errores.
- [ ] **Step 3:** Verificar en vivo: bug 1 (detalle del turno nuevo), notificación "Nuevo anuncio" en castellano, link del mail de informe abre `/reports`, el 403 del paso 7 se lee bien en la web.
- [ ] **Step 4:** Grabar el ensayo como video de respaldo.
- [ ] **Step 5:** Corregir el guion con lo encontrado, commit y push en `docs/demo-defensa`.
- [ ] **Step 6:** Volver a cero y confirmar `REPOPULATE=false`.
