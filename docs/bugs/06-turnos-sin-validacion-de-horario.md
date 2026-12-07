# 06 · Turnos sin validación de horario

**Prioridad:** Media · **Riesgo del arreglo:** Medio (puede rechazar turnos que hoy la web guarda) · **Archivo:** `services/ScheduleService.kt:14`

## Qué pasa
Tres problemas relacionados en `POST /schedules`:
1. Si no viene `durationMinutes` ni `hourTo`/`minuteTo`, responde **500** en vez de 400.
2. Un turno de 23:30 con `durationMinutes: 60` se guarda con `hourTo = 24`.
3. Se acepta un fin anterior al inicio. Desde la web (Scheduler) un evento que termina a las 00:00 del día siguiente se manda como `hourTo: 0` y se guarda así.

## Cómo se reproduce
Tests en `ScheduleAndSpecialtyControllerTest`:
- "create sin duración ni hora de fin responde 500 (bug conocido)"
- "create que cruza la medianoche guarda hourTo 24 (bug conocido)"

## Causa
`createSchedule` calcula el fin pero no valida el resultado, y la `IllegalArgumentException` termina en el `GlobalExceptionHandler`, que convierte toda `RuntimeException` en 500.

## Arreglo propuesto
```kotlin
val start = hourFrom * 60 + minuteFrom
require(totalMinutesTo > start) { "El turno debe terminar después de empezar" }
require(totalMinutesTo <= 24 * 60) { "El turno debe terminar el mismo día" }
```
Y en `GlobalExceptionHandler` agregar un handler específico:
```kotlin
@ExceptionHandler(IllegalArgumentException::class)
fun handleBadRequest(e: IllegalArgumentException) =
    ResponseEntity(mapOf("error" to (e.message ?: "Datos inválidos")), HttpStatus.BAD_REQUEST)
```
**Ojo:** ese handler global afecta a todos los controllers que dejan escapar una `IllegalArgumentException`. Revisar la suite completa; si algo cambia de 500 a 400 en otro endpoint, es una mejora, pero hay que confirmarlo. La alternativa más acotada es un try/catch en `ScheduleController.create`.

Antes de aplicarlo, decidir qué hacer con la web: si se permiten turnos hasta las 00:00, el Scheduler tiene que mandar `hourTo: 24, minuteTo: 0` o el backend tiene que tratar `0:00` como fin de día.

## Cómo verificar que no rompe nada
- Cambiar los dos tests "(bug conocido)" para que esperen 400.
- Nuevo test: fin antes del inicio → 400.
- "create con duración calcula el fin" y "create con hora de fin explícita" siguen pasando.
- Prueba manual en el Scheduler: crear un turno normal y uno que termine a la medianoche.
