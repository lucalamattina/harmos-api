# Harmos API

API REST de Harmos, el sistema de gestión de pacientes, informes, horarios y anuncios para el equipo terapéutico de Harmos Asociación Civil. La consume el frontend [harmos-web](https://github.com/lucalamattina/harmos-web).

## Tecnologías

- Kotlin y Spring Boot 2.7 sobre Java 17
- Spring Security con autenticación por JWT
- Spring Data JPA con PostgreSQL (H2 en los tests)
- Cloudinary para imágenes y archivos, entregados con URLs firmadas que vencen
- Envío de mails por SMTP
- Gradle, JUnit 5, Mockito y MockMvc

## Estructura

| Paquete | Contenido |
|---|---|
| `app/controller` | Endpoints REST |
| `app/config` | Seguridad, CORS y carga de datos de demo |
| `services` | Lógica de negocio |
| `persistence` | Repositorios JPA |
| `models` | Entidades |
| `dtos` | Requests y responses |
| `security` | Filtro JWT y resolución del usuario actual |

El modelo de datos está en [docs/database-erd.md](docs/database-erd.md).

## Ejecutar localmente

Requisitos: JDK 17 y Docker.

1. Levantar PostgreSQL:

   ```bash
   make start-db
   ```

   Crea la base `harmos-db` y el usuario `harmos-db-owner`, con la contraseña definida en `local-env/setup-db.sql`.

2. Definir las variables de entorno y levantar la API:

   ```bash
   export JDBC_DATABASE_URL='jdbc:postgresql://localhost:5432/harmos-db?user=harmos-db-owner&password=<contraseña>'
   export JWT_SECRET=<un texto largo y aleatorio>
   export REPOPULATE=true
   ./gradlew bootRun
   ```

   La API queda en `http://localhost:8080/api`.

### Variables de entorno

| Variable | Obligatoria | Uso |
|---|---|---|
| `JDBC_DATABASE_URL` | Sí | Conexión a PostgreSQL |
| `JWT_SECRET` | Sí | Firma de los tokens |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Para subir y ver archivos | Credenciales de Cloudinary |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | Para enviar mails | Servidor SMTP (por defecto Gmail, puerto 587) |
| `FRONTEND_URL` | No | Origen permitido por CORS y base de los links de los mails. `http://localhost:3000` siempre está permitido |
| `PORT` | No | Puerto HTTP (por defecto 8080) |
| `REPOPULATE` | No | Con `true`, borra la base y carga los datos de demo al arrancar |

### Datos de demo

Con `REPOPULATE=true`, al arrancar se cargan especialidades, usuarios, pacientes, horarios, anuncios, informes y notificaciones de ejemplo, definidos en `DemoData`. Todos los nombres son inventados. Los usuarios del equipo usan la contraseña `password`. Si Cloudinary no está disponible, los anuncios se cargan sin archivos y los informes con archivo se omiten.

## Tests

```bash
./gradlew test
```

No necesitan base ni servicios externos: usan H2 en memoria y mocks.

## Integración y deploy

- GitHub Actions corre los tests en cada pull request y en cada push a `main`.
- Heroku (`harmos-api-v2`) deploya `main` automáticamente cuando pasan los tests.
