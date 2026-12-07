# 02 · El mail de anuncios tiene atributos HTML rotos

**Prioridad:** Alta (arreglo trivial y visible) · **Riesgo del arreglo:** Muy bajo · **Archivo:** `models/EmailTemplate.kt:62` y `:69`

## Qué pasa
En cada mail de "Nuevo anuncio", el bloque "Especialidades" sale sin estilos porque el HTML queda `style=\"font-size: ...\"`, con barras invertidas literales. El bloque de imagen tiene el mismo problema (hoy no se usa porque nunca se pasa `imageUrl`, pero si se empieza a usar la imagen no se va a ver).

## Cómo se reproduce
Crear un anuncio con el envío de mails activo y ver el código fuente del mail recibido.

Test: `EmailTemplateTest` › "announcementNotification deja barras invertidas literales en atributos (bug conocido)".

## Causa
Dentro de un raw string de Kotlin (`"""..."""`), `\"` no es un escape: queda como barra + comilla.

## Arreglo propuesto
Sacar las barras en las dos líneas:

```kotlin
"""<div style="font-size: 15px; color: #666; margin-bottom: 12px;"><strong>Especialidades:</strong> $specialties</div>"""
"""<img src="$imageUrl" alt="Imagen del anuncio" style="width:100%;max-height:220px;..." />"""
```

## Cómo verificar que no rompe nada
- Cambiar el test "(bug conocido)" para que pida `src="https://img"` y que el body **no** contenga `\"`.
- Los demás tests de `EmailTemplateTest` y `AsyncNotificationServiceTest` siguen pasando.
- Prueba manual: crear un anuncio y revisar el mail (o loguear `template.body`).
