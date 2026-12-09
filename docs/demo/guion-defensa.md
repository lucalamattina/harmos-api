# Guion de la demo — Defensa de Harmos

Duración objetivo: unos 30 minutos. Presenta: Luca. Textos para pegar: [kit/textos.md](kit/textos.md).

**La historia:** Camila Torres, psicóloga, empieza a trabajar en Harmos. La directora le prepara todo: la da de alta, ingresa a sus dos primeros pacientes, le arma la agenda y avisa al equipo. Camila entra por primera vez, ve lo suyo (y no lo ajeno) y carga su primer informe. Su coterapeuta se entera y la directora ajusta el equipo de una paciente. Al final, el jurado entra desde sus celulares.

**Personajes:**

| Quién | Rol | Ventana |
|---|---|---|
| Laura Méndez | Directora, administradora | Admin: Chrome normal |
| Camila Torres | Psicóloga nueva | Camila: Chrome incógnito |
| Sofía Bianchi | Fonoaudióloga, coterapeuta de Benjamín | Sofía: Edge u otro perfil de Chrome |

**Pacientes nuevos de Camila:** Benjamín Ferrari (con Sofía) y Julieta Navarro.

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
- [ ] Cerrar sesión en todas las ventanas y celulares: después de volver a cero, las sesiones viejas dejan de valer.
- [ ] Entrar como `admin1@harmos.example.com` / `password` y verificar:
  - 6 anuncios, incluido **"Jornada de juego inclusivo en la plaza del barrio"**.
  - 15 pacientes. **No** existen Camila Torres, Benjamín Ferrari ni Julieta Navarro (si existen, no se volvió a cero).
  - La especialidad se llama **Kinesiología** y no existe Musicoterapia.
  - En Horarios, el jueves 11:00 tiene el turno de Carolina Ruiz con **Renata Aguirre**.
  - 8 informes.
- [ ] Abrir la web una vez en cada navegador que vas a usar. Si aparece "Nueva versión disponible. ¿Recargar la página?", aceptá: que no salte en plena demo.
- [ ] Escanear el QR con tu celular y verificar que abre la web.
- [ ] Nadie despliega nada desde ahora hasta después de la defensa.

### 10 minutos antes

- [ ] Abrir la web y la API una vez, para que el primer pedido no tarde.
- [ ] Preparar las tres ventanas sin sesión iniciada (tabla de personajes).
- [ ] Abrir tu casilla personal de mail en una pestaña. No la cuenta de Gmail que envía los mails de la app: ahí llegan los rebotes.
- [ ] Tener la carpeta `kit/` en el escritorio y `textos.md` abierto.
- [ ] Tener lista la diapositiva del QR, con las cuentas `jurado1/2/3@harmos.example.com` y la clave `harmos2026`.
- [ ] Tener a mano el video de respaldo del ensayo.
- [ ] Zoom del navegador en 110–125% para que se lea en el proyector.

**Sesión:** dura 30 minutos. Logueá cada ventana recién cuando la uses. Si una ventana te saca al login, volvé a entrar sin dramatizar: "vuelvo a la cuenta de la directora".

**Archivos:** los links a informes y adjuntos vencen a los 10 minutos. Si un visor quedó abierto mucho tiempo, cerralo y volvé a abrir el archivo.

**Si vas justo de tiempo**, saltá en este orden: el turno de Julieta (paso 4), el momento técnico con F12 (paso 7) y la búsqueda por especialidad (paso 3).

---

# Acto 1 — La directora prepara la llegada de Camila · Ventana Admin

## Paso 1 — El problema y el tablero de anuncios (3 min)

**Decí:** "Harmos es un centro terapéutico para chicos con afecciones del neurodesarrollo. Hoy la información clínica y la comunicación del equipo viven en mails, papeles y archivos sueltos. Vamos a seguir a Camila, una psicóloga que empieza a trabajar en el centro."

**Hacé:**
1. Login con `admin1@harmos.example.com` / `password`. "Entro como Laura Méndez, la directora, que tiene rol de administradora."
2. Mostrá el tablero de anuncios: autor, fecha y especialidades destinatarias.
3. Abrí **"Capacitación: abordaje sensorial en niños con TEA"**: la imagen y el PDF adjunto se abren sin salir de la app. Cerrá.
4. **"La jornada de juego ya pasó, así que la directora la saca del tablero":** en la tarjeta **"Jornada de juego inclusivo en la plaza del barrio"**, ícono de tacho (arriba a la derecha) → **Confirmar**.

**Se ve:** el anuncio desaparece del tablero.

**Si falla:** si el PDF no carga, mostrá solo la imagen y seguí. Si al borrar aparece un error en lugar del tablero, recargá la página.

---

## Paso 2 — Especialidades y alta de Camila (3 min)

**Decí:** "Las especialidades del centro las administra la directora. Este año se suma Musicoterapia, y Kinesiología pasa a llamarse Kinesiología pediátrica."

**Hacé:**
1. Ícono de persona con escudo (arriba a la derecha) → **Panel de Administración** → pestaña **Especialidades**.
2. **+ Nueva Especialidad** → `Musicoterapia` → **Crear Especialidad**.
3. Lápiz de **Kinesiología** → `Kinesiología pediátrica` → **Guardar Cambios**.
4. Pestaña **Usuarios**: Diego Sosa ya aparece con "Kinesiología pediátrica". "El cambio llega a todos los que tienen esa especialidad."
5. **"Ahora sí, Camila":** **Nuevo Usuario** → datos de `textos.md`, con **tu mail real** → **Crear Usuario**.

**Se ve:** Camila Torres en la lista, con Psicología.

**Si falla:** si da "Error al guardar usuario", revisá que la clave tenga 8 o más caracteres y que el mail no exista. Si existe, no se volvió a cero: usá otro mail tuyo.

---

## Paso 3 — Ingresan los pacientes de Camila (4 min)

**Decí:** "Con Camila llegan dos pacientes nuevos al centro. Primero, cómo se encuentra a un paciente entre todos los que atiende Harmos."

**Hacé:**
1. Pestaña **Pacientes**. Mostrá la búsqueda y los filtros:
   - **Buscar por nombre:** `Aguirre` → Renata Aguirre, "Dado de alta".
   - **Estado:** "Derivado". **Especialidad:** "Fonoaudiología". **Terapeuta:** `Bianchi`.
   - **Limpiar Filtros**.
2. **+ Nuevo Paciente** → **Benjamín Ferrari** → en la tabla de terapeutas, seleccioná **Camila Torres** y **Sofía Bianchi** → **Guardar Paciente**.
3. **+ Nuevo Paciente** → **Julieta Navarro** → seleccioná solo **Camila Torres** → **Guardar Paciente**.
4. Buscá `Ferrari` → ícono de ojo (**Ver paciente**): teléfono, estado, los dos terapeutas asignados y todavía ningún informe.

**Decí:** "Crear, editar y asignar pacientes es exclusivo de la administración. Eso lo controla el servidor, no solo la pantalla: lo vamos a ver en un rato."

---

## Paso 4 — La agenda (3 min)

**Decí:** "Cada paciente tiene turnos fijos semanales con cada terapeuta. Antes de agendar a Camila, la directora limpia la agenda: Renata Aguirre recibió el alta, pero su turno de los jueves sigue ahí."

**Hacé:**
1. Pestaña **Horarios**. Mostrá la semana y el cartel de "Vista de Administrador".
2. **Filtros** → **Paciente:** `Aguirre` → tocá **Renata Aguirre** en la lista ("Seleccionado: …").
3. Clic sobre el turno del **jueves 11:00** → el detalle muestra paciente y horario → **Eliminar** → **Eliminar**.
4. **Limpiar Filtros**.
5. Arrastrá sobre el hueco **martes 10:00–11:00** → **Crear evento** → terapeuta **Camila Torres**, paciente **Benjamín Ferrari** → **Guardar**.
6. Lo mismo el **jueves 11:00–12:00**, el horario que liberó Renata, con **Camila Torres** y **Julieta Navarro**.
7. Clic sobre uno de los turnos nuevos: el detalle muestra paciente y horario.

**Se ve:** el turno de Renata desaparece y Camila queda con dos turnos.

**Si falla:** si el detalle de un turno nuevo aparece vacío, recargá la página.

---

## Paso 5 — Anuncio de bienvenida (2 min)

**Decí:** "La directora avisa al área de Psicología. Los destinatarios reciben una notificación dentro de la app y un mail. Todo eso corre en segundo plano, sin demorar la publicación."

**Hacé:** pestaña **Anuncios** → **+ Nuevo Anuncio** → completá con `textos.md`, eligiendo Psicología, la imagen y el PDF del kit → **Crear Anuncio**.

**Se ve:** el anuncio arriba de todo, con la imagen y el adjunto.

---

# Acto 2 — El primer día de Camila · Ventana Camila

## Paso 6 — Primer ingreso (3 min)

**Decí:** "Camila recibió una clave temporal. La cambia sola, con la recuperación de contraseña por mail."

**Hacé:**
1. En la ventana incógnito, abrí la web → **¿Olvidaste tu contraseña?** → tu mail → **Enviar Instrucciones**.
2. En tu casilla, abrí el mail de Harmos y tocá el botón.
3. Escribí la clave nueva `Harmos2026` y mostrá cómo se completa la lista de requisitos de seguridad → **Cambiar Contraseña**.
4. Login con tu mail y `Harmos2026`.

**Decí:** "El link es de un solo uso y vence en 24 horas."

**Si falla:** si el mail tarda más de un minuto, entrá con la clave temporal `Temporal2026`, seguí con la demo y mostrá el mail cuando llegue.

---

## Paso 7 — Lo que ve Camila, y lo que no (6 min)

**Decí:** "Camila ve solo lo que necesita para trabajar."

**Hacé:**
1. **Campana:** la notificación **"Nuevo anuncio: Bienvenida a la Lic. Camila Torres"** → tocala: se abre el anuncio. "Cada anuncio nuevo le llega como notificación a las especialidades destinatarias."
2. Menú de usuario → **Perfil** → **Mis Pacientes**: Benjamín Ferrari y Julieta Navarro.
3. **Horarios** → filtrá por terapeuta `Torres`: sus turnos del martes y del jueves.
4. **Pacientes:** no tiene botones para crear, editar ni borrar.
5. **Los informes de otros pacientes no los ve:**
   - Buscá `Benítez` → ojo sobre **Tomás Benítez**: "No estás asignado a este paciente, por lo que no puedes ver sus informes."
   - Pestaña **Informes**: la lista está vacía y el cartel dice "Está viendo los informes de sus pacientes".

   **Decí:** "En el sistema hay ocho informes de otros terapeutas. Camila no ve ninguno: cada terapeuta ve solo los informes de los pacientes que atiende."
6. **Momento técnico.** Abrí las herramientas del navegador (F12) en la pestaña **Red**. "¿Y si alguien se saltea la pantalla?" → **+ Nuevo Informe** → paciente Benjamín Ferrari con **especialidad Fonoaudiología** → **Crear Informe**.
   - En pantalla aparece **"No tienes permiso para realizar esta acción"**.
   - En la pestaña Red, el pedido `reports` tiene estado **403** y la respuesta dice `{"error":"El doctor no tiene esta especialidad"}`.

   **Decí:** "El backend valida que la profesional esté asignada al paciente y que el informe sea de su especialidad. La seguridad no depende de esconder botones." Cerrá F12.
7. Ahora el informe correcto: especialidad **Psicología**, archivo `kit/informe-admision-ferrari.pdf` → **Crear Informe**. Aparece en su lista.

**Si falla:** si la pestaña Red no muestra el pedido, alcanza con el mensaje en pantalla y la explicación.

---

# Acto 3 — El equipo · Ventana Sofía, después Admin

## Paso 8 — La coterapeuta se entera y abre los informes (4 min) · Ventana Sofía

**Decí:** "Sofía, la fonoaudióloga de Benjamín, se entera del informe nuevo sin que nadie le mande un mail con datos clínicos: las notificaciones de informes son solo dentro de la app."

**Hacé:**
1. Login `sofia.bianchi@harmos.example.com` / `password` → **campana**:
   - "Se ha creado un nuevo reporte por Camila Torres para tu paciente Benjamín Ferrari…".
   - También tiene notificaciones de anuncios ("Nuevo anuncio: …").
2. **Informes:** está el de Camila. "Sofía sí lo ve, porque Benjamín es paciente de las dos: los informes se comparten dentro del equipo de cada paciente."
3. **PDF:** en el informe de Camila, ícono de hoja (**Ver archivo**): el PDF se ve dentro de la app. Cerrá.
4. **Word:** en **"Informe trimestral — Fonoaudiología — Oct 2026"** (de Tomás Benítez, escrito por Sofía), ícono de hoja: el documento de Word se ve sin descargarlo. Cerrá.

**Si falla:** si el Word no carga en unos segundos, usá el botón **Descargar** del visor y abrilo en Word.

---

## Paso 9 — La directora ajusta el equipo de Julieta (3 min) · Ventana Admin

**Decí:** "En la admisión, Camila vio que Julieta también necesita kinesiología. La directora le suma un kinesiólogo."

**Hacé** (si te sacó la sesión, volvé a entrar):
1. **Pacientes** → buscá `Navarro` → lápiz (**Editar paciente**).
2. Mostrá que se pueden cambiar los datos y el estado.
3. En **Agregar nuevos terapeutas**, seleccioná **Diego Sosa** (Kinesiología pediátrica) → **Guardar Cambios**.
4. Ojo (**Ver paciente**) sobre Julieta: ahora tiene a Camila y a Diego.
5. **Informes:** la directora ve los nueve, incluido el de Camila. "Es la única que ve todo."

---

## Paso 10 — El jurado, desde sus celulares (3 min) · Diapositiva QR + Ventana Admin

**Decí:** "Para terminar, los invito a entrar ustedes, desde sus celulares, como terapeutas de Psicopedagogía."

**Hacé:**
1. Mostrá la diapositiva del QR: jurado 1, 2 y 3, clave `harmos2026`.
2. Mientras entran, contá: "Cada uno ve sus pacientes, su agenda y los informes de sus pacientes. Es la misma app que en la computadora, con diseño responsive."
3. Desde la ventana Admin, publicá el anuncio final de `textos.md` para Psicopedagogía.
4. Pediles que recarguen y abran la **campana**: les llegó la notificación del anuncio nuevo.

**Si falla:** si el wifi no anda, mostrá la vista mobile en el proyector con las herramientas de Chrome (F12 → ícono de dispositivo → iPhone).

**Cierre:** "Harmos centraliza pacientes, agenda, informes y comunicación del equipo, con control de acceso por roles. Gracias."

---

## Si Heroku está caído

Pasá directo al video del ensayo y narralo con este mismo guion.
