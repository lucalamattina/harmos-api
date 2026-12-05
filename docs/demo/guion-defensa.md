# Guion de la demo — Defensa de Harmos

Duración objetivo: unos 28 minutos. Presenta: Luca. Textos para pegar: [kit/textos.md](kit/textos.md).

**La historia:** llega un paciente nuevo a Harmos. La directora da de alta a una psicóloga nueva y al paciente, le arma la agenda y avisa al equipo. La psicóloga entra por primera vez, ve todo lo suyo y carga su primer informe. La coterapeuta se entera y la directora lo corrige. Al final, el jurado entra desde sus celulares.

---

## Checklist

### La noche anterior

- [ ] Volver a cero los datos de producción:
  ```bash
  heroku config:set -a harmos-api-v2 REPOPULATE=true
  heroku logs -a harmos-api-v2 --tail     # esperar "Demo data loaded: ... 8 reports ..." y cortar con Ctrl+C
  heroku config:set -a harmos-api-v2 REPOPULATE=false
  ```
- [ ] Confirmar que `heroku config -a harmos-api-v2` **no** muestra `REPOPULATE: true`.
- [ ] Entrar como `admin1@harmos.example.com` / `password` y verificar que se ven los 6 anuncios, los 15 pacientes, la agenda llena y los 8 informes.
- [ ] Probar que `Camila Torres` **no existe** (si existe, no se volvió a cero).
- [ ] Escanear el QR con tu celular y verificar que abre la web.

### 10 minutos antes

- [ ] Abrir la web y la API una vez, para que el primer pedido no tarde.
- [ ] Preparar tres ventanas sin sesión iniciada:
  1. **Admin:** Chrome normal.
  2. **Camila:** Chrome incógnito.
  3. **Sofía (coterapeuta):** Edge u otro perfil de Chrome.
- [ ] Abrir tu casilla personal de mail en una pestaña. No la cuenta de Gmail que envía los mails de la app: ahí llegan los rebotes.
- [ ] Tener la carpeta `kit/` en el escritorio y `textos.md` abierto.
- [ ] Tener lista la diapositiva del QR, con las cuentas `jurado1/2/3@harmos.example.com` y la clave `harmos2026`.
- [ ] Tener a mano el video de respaldo del ensayo.
- [ ] Zoom del navegador en 110–125% para que se lea en el proyector.

**Sesión:** dura 30 minutos. Logueá cada ventana recién cuando la uses. Si una ventana te saca al login, volvé a entrar sin dramatizar: "vuelvo a la cuenta de la directora".

---

## Paso 1 — El problema y el tablero de anuncios (2 min) · Ventana Admin

**Decí:** "Harmos es un centro terapéutico para chicos con afecciones del neurodesarrollo. Hoy la información clínica y la comunicación del equipo viven en mails, papeles y archivos sueltos. Vamos a ver un caso real de punta a punta: llega un paciente nuevo."

**Hacé:**
1. Login con `admin1@harmos.example.com` / `password`. Comentá: "Entro como Laura Méndez, la directora, que tiene rol de administradora."
2. Mostrá el tablero de anuncios: autor, fecha y especialidades destinatarias.
3. Abrí **"Capacitación: abordaje sensorial en niños con TEA"**. Mostrá la imagen y el PDF adjunto en el visor.

**Se ve:** anuncios en castellano, con imagen y PDF que se abren sin salir de la app.

**Si falla:** si el PDF no carga en el visor, mostrá solo la imagen y seguí.

---

## Paso 2 — Alta de la psicóloga nueva (3 min) · Ventana Admin

**Decí:** "Se suma una psicóloga al equipo. La directora le crea la cuenta y le asigna su especialidad."

**Hacé:**
1. Ícono de persona con escudo (arriba a la derecha) → Panel de Administración.
2. Mostrá rápido el filtro de usuarios por especialidad (por ejemplo Fonoaudiología).
3. **Nuevo Usuario** → completá con los datos de `textos.md`, con **tu mail real** → **Crear Usuario**.
4. Pestaña **Especialidades** → **Nueva Especialidad** `Musicoterapia` → aparece → borrala.

**Se ve:** Camila Torres en la lista, con Psicología.

**Si falla:** si da "Error al guardar usuario", revisá que la clave tenga 8 o más caracteres y que el mail no exista. Si existe, no se volvió a cero: usá otro mail tuyo.

---

## Paso 3 — Alta del paciente (4 min) · Ventana Admin

**Decí:** "Ahora damos de alta al paciente y le asignamos el equipo que lo va a atender: psicología y fonoaudiología."

**Hacé:**
1. Pestaña **Pacientes**. Mostrá los filtros: por estado ("Dado de alta", "Derivado") y por terapeuta ("Bianchi").
2. **Nuevo Paciente** → Benjamín Ferrari → en la tabla de terapeutas, seleccioná Camila Torres y Sofía Bianchi → **Guardar Paciente**.
3. **Ver** sobre Benjamín: se ven los dos terapeutas asignados y todavía no tiene informes.

**Decí:** "Crear, editar y asignar pacientes es exclusivo de la administración. Eso lo controla el servidor, no solo la pantalla: lo vamos a ver en un rato."

---

## Paso 4 — La agenda semanal (3 min) · Ventana Admin

**Decí:** "Cada paciente tiene turnos fijos semanales con cada terapeuta."

**Hacé:**
1. Pestaña **Horarios**. Mostrá la semana llena y los colores.
2. Filtrá por terapeuta "Bianchi" y después limpiá el filtro.
3. Clic en el hueco **martes 10:00–11:00** → **Crear evento** → terapeuta Camila Torres, paciente Benjamín Ferrari → **Guardar**.
4. Lo mismo el **jueves 10:00–10:45** con Sofía Bianchi.
5. Clic sobre uno de los turnos nuevos: el detalle muestra paciente y horario.

**Si falla:** si el detalle aparece vacío, recargá la página. Ese bug está arreglado, así que si pasa, anotalo.

---

## Paso 5 — Anuncio al equipo de Psicología (3 min) · Ventana Admin

**Decí:** "La directora avisa al área de Psicología. Los destinatarios reciben una notificación dentro de la app y un mail. Todo eso corre en segundo plano, sin demorar la publicación."

**Hacé:** pestaña **Anuncios** → **Nuevo Anuncio** → completá con `textos.md`, eligiendo Psicología, la imagen y el PDF del kit → **Crear Anuncio**.

**Se ve:** el anuncio arriba de todo, con la imagen y el adjunto.

---

## Paso 6 — Primer ingreso de la psicóloga (3 min) · Ventana Camila

**Decí:** "Camila recibió una clave temporal. La cambia sola, con la recuperación de contraseña por mail."

**Hacé:**
1. En la ventana incógnito, abrí la web → **¿Olvidaste tu contraseña?** → tu mail → **Enviar Instrucciones**.
2. En tu casilla, abrí el mail de Harmos y tocá el botón.
3. Escribí la clave nueva `Harmos2026` y mostrá cómo se completa la lista de requisitos de seguridad → **Cambiar Contraseña**.
4. Login con tu mail y `Harmos2026`.

**Decí:** "El link es de un solo uso y vence en 24 horas."

**Si falla:** si el mail tarda más de un minuto, entrá con la clave temporal `Temporal2026`, seguí con la demo y mostrá el mail cuando llegue.

---

## Paso 7 — Lo que ve una terapeuta, y lo que no puede hacer (5 min) · Ventana Camila

**Decí:** "Camila ve solo lo que necesita para trabajar."

**Hacé:**
1. **Campana:** la notificación "Nuevo anuncio: Bienvenida a la Lic. Camila Torres". Si no aparece, cambiá de sección o recargá; la app busca notificaciones nuevas cada 2 minutos.
2. **Perfil** (menú de usuario) → "Mis pacientes": aparece Benjamín Ferrari.
3. **Horarios** → filtrá por "Ferrari": su turno del martes.
4. **Pacientes:** no tiene botones para crear, editar ni borrar pacientes.
5. **Momento técnico.** Antes de empezar, abrí las herramientas del navegador (F12) en la pestaña **Red**. "¿Y si alguien se saltea la pantalla?" → **Informes** → **Nuevo Informe** → paciente Benjamín Ferrari con **especialidad Fonoaudiología** → **Crear Informe**.
   - En pantalla aparece **"No tienes permiso para realizar esta acción"**.
   - En la pestaña Red, el pedido `reports` tiene estado **403** y la respuesta dice `{"error":"El doctor no tiene esta especialidad"}`.

   **Decí:** "El backend valida que la profesional esté asignada al paciente y que el informe sea de su especialidad. La seguridad no depende de esconder botones." Cerrá F12.
6. Ahora el informe correcto: especialidad **Psicología**, archivo `kit/informe-admision-ferrari.pdf` → **Crear Informe**.

**Si falla:** si la pestaña Red no muestra el pedido, alcanza con el mensaje en pantalla y la explicación.

---

## Paso 8 — La coterapeuta se entera y la directora corrige (3 min) · Ventana Sofía, después Admin, después Camila

**Decí:** "La fonoaudióloga de Benjamín se entera del informe nuevo sin que nadie le mande un mail con datos clínicos: las notificaciones de informes son solo dentro de la app."

**Hacé:**
1. Ventana Sofía: login `sofia.bianchi@harmos.example.com` / `password` → campana: "Se ha creado un nuevo reporte por Camila Torres para tu paciente Benjamín Ferrari…".
2. **Informes** → el informe de Camila → ojo (detalle) → hoja (ver el PDF) → descargar.
3. Ventana Admin (si te sacó la sesión, volvé a entrar): **Informes** → lápiz sobre el informe de Camila → título "(revisado)" → **Actualizar Informe**.
4. Ventana Camila: recargá → campana: "Se ha modificado por Laura Méndez tu reporte…".

**Decí:** "Así se resuelve la corrección de informes, que hoy pasa por mails sueltos."

---

## Paso 9 — El jurado, desde sus celulares (3 min) · Diapositiva QR + Ventana Admin

**Decí:** "Para terminar, los invito a entrar ustedes, desde sus celulares, como terapeutas de Psicopedagogía."

**Hacé:**
1. Mostrá la diapositiva del QR: jurado 1, 2 y 3, clave `harmos2026`.
2. Mientras entran, contá: "Cada uno tiene sus pacientes, su agenda e informes propios. Es la misma app que en la computadora, con diseño responsive."
3. Desde la ventana Admin (volvé a loguearte si pasaron más de 25 minutos), publicá el anuncio final de `textos.md` para Psicopedagogía.
4. Pediles que toquen **Anuncios** o recarguen y abran la **campana**.

**Si falla:** si el wifi no anda, mostrá la vista mobile en el proyector con las herramientas de Chrome (F12 → ícono de dispositivo → iPhone).

**Cierre:** "Harmos centraliza pacientes, agenda, informes y comunicación del equipo, con control de acceso por roles. Gracias."

---

## Si Heroku está caído

Pasá directo al video del ensayo y narralo con este mismo guion.
