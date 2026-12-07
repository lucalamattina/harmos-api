# Bugs encontrados al subir la cobertura

Cada bug tiene su archivo con: qué pasa, cómo se reproduce, la causa, el arreglo propuesto, el riesgo y cómo verificar que no rompe nada.

**Recomendación para esta semana:** no arreglar nada antes de la defensa. Ninguno de estos bugs rompe la demo normal desde la web, y cualquier cambio en `main` ahora es un riesgo sin beneficio para la presentación. Después de la defensa, ir de a uno, en este orden, con un PR por bug.

Prioridad según si se puede disparar desde la web (`harmos-web`), el daño que hace y el riesgo del arreglo.

| # | Bug | ¿Se dispara desde la web? | Daño | Riesgo del arreglo | Prioridad |
|---|---|---|---|---|---|
| [01](01-borrar-especialidad-deja-datos-a-medias.md) | Borrar una especialidad con reportes deja a los doctores sin especialidad | Sí (Panel de admin) | Pérdida de datos silenciosa | Bajo | **Alta** |
| [02](02-mail-de-anuncios-con-html-roto.md) | El mail de anuncios tiene atributos HTML rotos | Sí (cada anuncio nuevo) | Estético, en mails reales | Muy bajo | **Alta** |
| [03](03-updateuser-guarda-cambios-parciales.md) | `updateUser` guarda cambios aunque devuelva error | Poco probable (la web elige de una lista) | Datos inconsistentes | Bajo | Media |
| [04](04-login-vacio-responde-500.md) | Login con campos vacíos o JSON inválido responde 500 | Sí, si se manda vacío | Mensaje de error incorrecto | Bajo | Media |
| [05](05-archivos-huerfanos-al-crear-reporte.md) | Archivos huérfanos en Cloudinary al fallar la creación de un reporte | Sí (403 o paciente inválido) | Basura en Cloudinary | Medio | Media |
| [06](06-turnos-sin-validacion-de-horario.md) | Turnos sin validación de horario | Sí (turno que termina a medianoche) | Turnos con horario inválido | Medio | Media |
| [07](07-defaults-de-kotlin-ignorados-en-json.md) | Se ignoran los valores por defecto de los DTOs al recibir JSON | No (la web manda todos los campos) | 500 para clientes de la API | **Medio-alto** (cambia toda la deserialización) | Baja |
| [08](08-borrar-archivo-de-anuncio-antes-de-validar.md) | `DELETE /announcements/{id}/files` borra antes de validar | No (la web no usa ese endpoint) | Archivo borrado con respuesta 400 | Bajo | Baja |
| [09](09-rama-token-expired-inalcanzable.md) | La rama "Token expired" nunca se ejecuta | Sí, pero el usuario ve 401 igual | Ninguno (código muerto) | Bajo | Baja |

## Cómo trabajar cada bug

1. Crear una rama desde `main`: `git checkout -b fix/NN-nombre`.
2. Leer el archivo del bug. El test marcado como "(bug conocido)" demuestra el comportamiento actual.
3. Cambiar ese test para que pida el comportamiento correcto y confirmar que falla.
4. Aplicar el arreglo y confirmar que ese test pasa.
5. Correr la suite completa: `./gradlew test`. Tienen que pasar todos (442 hoy).
6. Hacer la prueba manual que indica el archivo contra el entorno local (`make start-db` + backend + web).
