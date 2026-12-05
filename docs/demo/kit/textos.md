# Textos para pegar durante la demo

Copiá y pegá desde acá para no tipear en vivo.

## Paso 2: terapeuta nueva (Panel de administración → Nuevo Usuario)

| Campo | Valor |
|---|---|
| Nombre | `Camila` |
| Apellido | `Torres` |
| Email | **tu mail real** (el que vas a abrir en el paso 6) |
| Teléfono | `11-4987-2210` |
| Contraseña | `Temporal2026` |
| Especialidad | Psicología |
| Rol | Terapeuta |

Especialidad de prueba (para crear y borrar): nombre `Musicoterapia`.

## Paso 3: paciente nuevo (Pacientes → Nuevo Paciente)

| Campo | Valor |
|---|---|
| Nombre | `Benjamín` |
| Apellido | `Ferrari` |
| Teléfono | `11-5320-7781` |
| Terapeutas | Camila Torres (Psicología) y Sofía Bianchi (Fonoaudiología) |

## Paso 4: horarios (Horarios → clic en un hueco libre)

| Turno | Día y hora | Terapeuta | Paciente |
|---|---|---|---|
| 1 | Martes 10:00 a 11:00 | Camila Torres | Benjamín Ferrari |
| 2 | Jueves 10:00 a 10:45 | Sofía Bianchi | Benjamín Ferrari |

Sofía Bianchi no tiene otros turnos martes ni jueves de 10 a 12.

## Paso 5: anuncio (Anuncios → Nuevo Anuncio)

- **Título:** `Bienvenida a la Lic. Camila Torres`
- **Contenido:** `Les presentamos a Camila Torres, que se suma al área de Psicología. Va a atender martes y jueves por la mañana. En el PDF adjunto está su presentación. ¡Bienvenida al equipo!`
- **Especialidades:** Psicología
- **Imagen:** `kit/anuncio-bienvenida.png`
- **Archivo:** `kit/anuncio-bienvenida.pdf`

## Paso 6: nueva contraseña de Camila

`Harmos2026` (cumple 8+ caracteres, mayúscula, minúscula y número).

## Paso 7: informe (Informes → Nuevo Informe, logueada como Camila)

- **Título:** `Informe de admisión — Psicología`
- **Paciente:** Benjamín Ferrari
- **Especialidad:** Psicología
- **Archivo:** `kit/informe-admision-ferrari.pdf`

Momento técnico (antes del informe bueno): mismo formulario, pero con **Especialidad: Fonoaudiología** → en pantalla "No tienes permiso para realizar esta acción"; en F12 → Red, 403 con `{"error":"El doctor no tiene esta especialidad"}`.

## Paso 8: corrección del admin (Informes → editar el informe de Camila)

- **Título nuevo:** `Informe de admisión — Psicología (revisado)`

## Paso 9: cierre con el jurado

- **URL:** https://harmos-web-v2-72c3ed0dc563.herokuapp.com/ (QR en `qr-jurado.png`)
- **Cuentas:** `jurado1@harmos.example.com`, `jurado2@harmos.example.com`, `jurado3@harmos.example.com`
- **Contraseña:** `harmos2026`
- **Anuncio final** (desde admin):
  - Título: `¡Gracias por acompañarnos!`
  - Contenido: `Gracias al jurado por su tiempo y sus comentarios. Este anuncio les llegó porque su cuenta es del área de Psicopedagogía.`
  - Especialidades: Psicopedagogía
