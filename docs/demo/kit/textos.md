# Textos para pegar durante la demo

Copiá y pegá desde acá para no tipear en vivo.

## Paso 1: anuncio que se borra

`Jornada de juego inclusivo en la plaza del barrio`

## Paso 2: especialidades (Panel de Administración → Especialidades)

- **Nueva:** `Musicoterapia`
- **Renombrar:** Kinesiología → `Kinesiología pediátrica`

## Paso 2: terapeuta nueva (Panel de Administración → Usuarios → Nuevo Usuario)

| Campo | Valor |
|---|---|
| Nombre | `Camila` |
| Apellido | `Torres` |
| Email | **tu mail real** (el que vas a abrir en el paso 6) |
| Teléfono | `11-4987-2210` |
| Contraseña | `Temporal2026` |
| Especialidad | Psicología |
| Rol | Terapeuta |

## Paso 3: búsqueda y filtros (Pacientes)

- **Buscar por nombre:** `Aguirre`
- **Estado:** Derivado · **Especialidad:** Fonoaudiología · **Terapeuta:** `Bianchi`

## Paso 3: pacientes nuevos (Pacientes → Nuevo Paciente)

| Nombre | Apellido | Teléfono | Terapeutas |
|---|---|---|---|
| `Benjamín` | `Ferrari` | `11-5320-7781` | Camila Torres (Psicología) y Sofía Bianchi (Fonoaudiología) |
| `Julieta` | `Navarro` | `11-4732-9015` | Camila Torres (Psicología) |

## Paso 4: agenda (Horarios)

- **Borrar:** filtro Paciente `Aguirre` → turno del jueves 11:00 con Carolina Ruiz.
- **Crear** (arrastrar sobre el hueco):

| Turno | Día y hora | Terapeuta | Paciente |
|---|---|---|---|
| 1 | Martes 10:00 a 11:00 | Camila Torres | Benjamín Ferrari |
| 2 | Jueves 11:00 a 12:00 | Camila Torres | Julieta Navarro |

## Paso 5: anuncio (Anuncios → Nuevo Anuncio)

- **Título:** `Bienvenida a la Lic. Camila Torres`
- **Contenido:** `Les presentamos a Camila Torres, que se suma al área de Psicología. Va a atender martes y jueves por la mañana. En el PDF adjunto está su presentación. ¡Bienvenida al equipo!`
- **Especialidades:** Psicología
- **Imagen:** `kit/anuncio-bienvenida.png`
- **Archivo:** `kit/anuncio-bienvenida.pdf`

## Paso 6: nueva contraseña de Camila

`Harmos2026` (cumple 8+ caracteres, mayúscula, minúscula y número).

## Paso 7: lo que no ve Camila

- **Paciente ajeno:** buscar `Benítez` → ver Tomás Benítez.
- **Momento técnico** (antes del informe bueno): Nuevo Informe con paciente Benjamín Ferrari y **Especialidad: Fonoaudiología** → en pantalla "No tienes permiso para realizar esta acción"; en F12 → Red, 403 con `{"error":"El doctor no tiene esta especialidad"}`.

## Paso 7: informe (Informes → Nuevo Informe, logueada como Camila)

- **Título:** `Informe de admisión — Psicología`
- **Paciente:** Benjamín Ferrari
- **Especialidad:** Psicología
- **Archivo:** `kit/informe-admision-ferrari.pdf`

## Paso 8: informes que abre Sofía

- **PDF:** `Informe de admisión — Psicología` (el de Camila).
- **Word:** `Informe trimestral — Fonoaudiología — Oct 2026` (paciente Tomás Benítez).

## Paso 9: edición de Julieta (Pacientes → Navarro → Editar)

- **Agregar terapeuta:** Diego Sosa (Kinesiología pediátrica)

## Paso 10: cierre con el jurado

- **URL:** https://harmos-web-v2-72c3ed0dc563.herokuapp.com/ (QR en `qr-jurado.png`)
- **Cuentas:** `jurado1@harmos.example.com`, `jurado2@harmos.example.com`, `jurado3@harmos.example.com`
- **Contraseña:** `harmos2026`
- **Anuncio final** (desde admin):
  - Título: `¡Gracias por acompañarnos!`
  - Contenido: `Gracias al jurado por su tiempo y sus comentarios. Este anuncio les llegó porque su cuenta es del área de Psicopedagogía.`
  - Especialidades: Psicopedagogía
