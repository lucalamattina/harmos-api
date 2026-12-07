# 07 · Se ignoran los valores por defecto de los DTOs al recibir JSON

**Prioridad:** Baja (la web no lo dispara) · **Riesgo del arreglo:** Medio-alto · **Archivo:** `build.gradle.kts`

## Qué pasa
Los DTOs declaran campos opcionales con valor por defecto, pero ese valor no se usa. Si el cliente no manda el campo:
- `POST /announcements` sin `"specialties"` → 500 (debería significar "todas las especialidades").
- `POST /patients` sin `"status"` → 500 (debería ser `PENDING`).

La web siempre manda esos campos, así que hoy solo afecta a quien use la API directo (Postman, otros clientes).

## Cómo se reproduce
Test: `JsonBindingTest` › "los defaults de Kotlin no se aplican al deserializar (bug conocido)".

## Causa
Falta `jackson-module-kotlin`. Jackson construye los data classes por nombre de parámetro (`jackson-module-parameter-names`), pero no conoce los defaults de Kotlin, así que pasa `null` y Kotlin lanza NPE.

## Arreglo propuesto
```kotlin
implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
```
(Spring Boot 2.7.5 maneja la versión, 2.13.4.)

**Por qué el riesgo es medio-alto:** cambia cómo se deserializan **todos** los requests. Diferencias esperables:
- Un campo no nulo que falta sin default pasa de 500 (NPE) a 400 (`MissingKotlinParameterException`). Eso es una mejora, pero cambia respuestas.
- Las respuestas (serialización) en principio no cambian, pero hay que revisarlo.
- `AuthenticationFilter` usa `ObjectMapper()` propio, sin módulos: no le afecta.

## Cómo verificar que no rompe nada
- Cambiar el test "(bug conocido)" para que los dos JSON se deserialicen con `specialties = []` y `status = PENDING`.
- Correr la suite completa. Prestar atención a los tests de controllers que mandan JSON.
- En los tests standalone, `bootLikeJsonConverter()` (en `testutil/MockMvcSupport.kt`) debería registrar también `KotlinModule` para seguir imitando a producción.
- Prueba manual en la web: crear anuncio, crear paciente, crear usuario, editar reporte y crear turno.
- Probar la colección de Postman (`postman/`).
