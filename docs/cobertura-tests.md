# Cobertura de tests (rama `tests-cobertura`)

Medido con JaCoCo 0.8.11 sobre JDK 17 (`./gradlew test` genera `build/reports/jacoco/test/html/index.html` y `jacocoTestReport.csv`).
Se excluyen del reporte los DTOs (`dtos/**`) y `HarmosApplication`. No se modificó código de producción.

## Resumen

| | Antes | Después |
|---|---|---|
| Tests | 199 | 442 |
| Líneas (total) | 46.8% | **91.8%** |
| Ramas (total) | 25.4% | **82.2%** |

| Paquete | Líneas antes | Líneas después | Ramas antes | Ramas después |
|---|---|---|---|---|
| services | 29.7% | 96.1% | 15.8% | 88.7% |
| app.controller | 36.2% | 87.7% | 29.8% | 85.7% |
| security | 35.0% | 91.2% | 25.0% | 75.0% |
| models | 73.4% | 81.9% | 14.0% | 39.0% |
| app.config | 97.2% | 98.9% | 82.4% | 82.4% |
| app.config.demo | 95.5% | 95.5% | 81.8% | 81.8% |
| security.resolvers | 84.6% | 84.6% | 57.1% | 57.1% |
| exceptions | 87.5% | 87.5% | 50.0% | 50.0% |

Clases que más subieron: CloudinaryService 3% → 94.5%, AnnouncementController 8.5% → 96.6%,
AnnouncementService 9% → 98.7%, ReportService 21% → 98.7%, EmailService 13% → 100%,
ScheduleController 17% → 100%, ReportController 32% → 92.3%, AuthenticationFilter 15% → 100%,
PatientService / AppUserService / SpecialtyService ~30% → 100%.

## Tests nuevos

- `services/CloudinaryServiceTest`: validación de imágenes y documentos, uploads, borrado con reintentos y helpers de URLs. El cliente de Cloudinary se reemplaza por un mock (ningún test sale a la red).
- `services/EmailServiceTest`, `models/EmailTemplateTest`: JavaMailSender mockeado, inspección del MimeMessage real.
- `services/AnnouncementServiceTest`, `services/ReportServiceCrudTest`, `services/UserPatientSpecialtyServicesTest`: lógica y permisos con repositorios mockeados.
- `services/ServiceQueriesJpaTest`: las búsquedas con JPA Specifications (reportes, pacientes, usuarios) contra H2 real, incluido que un doctor no vea reportes de pacientes que no atiende.
- `app/controller/AnnouncementControllerTest`, `ReportControllerCrudTest`, `ScheduleAndSpecialtyControllerTest`: MockMvc con 401/403/404/400/500.
- `security/AuthFiltersIntegrationTest`: login real (`/authenticate`) y validación de JWT con la cadena de seguridad completa.
- `integration/JsonBindingTest`: deserialización con el ObjectMapper real de la app.

## Bugs encontrados

Cada bug tiene su archivo, con prioridad y plan de arreglo, en [`docs/bugs/`](bugs/README.md).

Los marcados con *(test)* tienen un test que fija el comportamiento actual con "(bug conocido)" en el nombre: cuando se arreglen, ese test va a fallar y hay que actualizarlo.

1. **Faltan los defaults de Kotlin al recibir JSON** *(test)*. El proyecto no tiene `jackson-module-kotlin`, así que los valores por defecto de los DTOs se ignoran. `POST /announcements` sin `"specialties"` responde 500 (aunque el campo es opcional), y lo mismo `POST /patients` sin `"status"`. Arreglo: agregar `com.fasterxml.jackson.module:jackson-module-kotlin`.
2. **`DELETE /announcements/{id}/files` borra antes de validar** *(test)*. Con un `type` inválido el archivo ya se borró de Cloudinary cuando responde 400, y el anuncio sigue apuntando a él. Además no verifica que `fileUrl` pertenezca al anuncio (el endpoint es solo para admin, así que el riesgo es menor).
3. **`AppUserService.updateUser` persiste cambios parciales** *(test)*. Si la especialidad no existe devuelve `null`, pero el nombre o teléfono ya modificados se guardan igual al cerrar la transacción.
4. **Borrar una especialidad con reportes deja datos a medias** *(test parcial)*. El DELETE falla por la FK de reportes (el controller responde 409), pero como `deletePatientById` no es `@Transactional`, en producción los usuarios y anuncios ya quedaron sin esa especialidad.
5. **Login con campos vacíos o JSON inválido responde 500** *(test)*. `AuthenticationFilter` lanza `RuntimeException` en vez de `AuthenticationException`, así que no pasa por `unsuccessfulAuthentication`.
6. **Rama "Token expired" inalcanzable** *(test)*. `AuthorizationFilter.authenticate()` atrapa `ExpiredJwtException` y devuelve null; el 401 lo da el entry point con "Unauthorized", nunca "Token expired".
7. **Turnos sin validación de horario** *(test)*. Sin `durationMinutes` ni `hourTo`/`minuteTo` el service lanza `IllegalArgumentException`, que termina en 500 en vez de 400. Un turno de 23:30 con 60 minutos se guarda con `hourTo = 24`.
8. **HTML roto en el mail de anuncios** *(test)*. `EmailTemplate.announcementNotification` usa `\"` dentro de un raw string, y las barras quedan literales en los atributos de `<img>` y del bloque de especialidades.
9. **Archivos huérfanos al crear reportes** (sin test). `POST /reports` sube el archivo a Cloudinary antes de validar paciente, especialidad y permisos; si después responde 400 o 403, el archivo queda subido.

## Lo que no se cubre razonablemente

- `PatientRepository.addDoctorToPatient` usa `ON CONFLICT DO NOTHING`, sintaxis de PostgreSQL que H2 no acepta.
- Lo que falta de CloudinaryService es la creación del cliente real (en los tests se reemplaza por un mock para no salir a la red) y los `catch` de `extractPublicId` y `getDocumentPages`, que ninguna entrada dispara.
- `UserController` y `PatientController` quedaron en ~60%: ya tenían tests de los casos principales y no eran prioridad.
- Las ramas de `equals`/`hashCode` de los modelos JPA.
