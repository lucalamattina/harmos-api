# 01 · Borrar una especialidad con reportes deja a los doctores sin especialidad

**Prioridad:** Alta · **Riesgo del arreglo:** Bajo · **Archivo:** `services/SpecialtyService.kt:42` (`deletePatientById`)

## Qué pasa
Desde el Panel de admin, al borrar una especialidad que tiene reportes asociados, la web muestra "Error al eliminar especialidad" (el backend responde 409). Pero antes de fallar el backend ya le sacó la especialidad a todos los doctores y anuncios que la tenían, y esos cambios quedan guardados. La especialidad sigue existiendo y los doctores quedan sin especialidad, sin que nadie se entere.

## Cómo se reproduce
1. Tener una especialidad con al menos un reporte y un doctor asignado.
2. Borrarla desde el Panel de admin: aparece el error.
3. Ver el perfil del doctor: ya no tiene especialidad.

Test: `ServiceQueriesJpaTest` › "borrar una especialidad con reportes falla por integridad referencial" (prueba la FK; el guardado parcial no se ve en un test `@DataJpaTest` porque ahí todo corre en una sola transacción).

## Causa
`deletePatientById` no es `@Transactional`. Cada `save` de usuarios y anuncios se confirma por separado, y recién al final el `delete` falla por la FK `reports.specialty_id`.

## Arreglo propuesto
Dos cambios, los dos en el service:

```kotlin
@Transactional
fun deletePatientById(id: Long): Boolean {
    val specialty = specialtyRepository.findById(id).orElse(null) ?: return false
    if (reportRepository.existsBySpecialtyId(id)) {
        throw DataIntegrityViolationException("Specialty $id is used by reports")
    }
    // ... resto igual
}
```

- `@Transactional` asegura que, si algo falla, no quede nada a medias.
- Chequear los reportes antes evita depender del error de la base. El controller ya traduce `DataIntegrityViolationException` a 409, así que la web no cambia.
- Hay que agregar `fun existsBySpecialtyId(specialtyId: Long): Boolean` a `ReportRepository` e inyectarlo en `SpecialtyService` (actualizar los constructores en los tests).
- Opcional: renombrar `deletePatientById` a `deleteSpecialtyById`. El nombre actual confunde.

Corregir también el mensaje `details` del controller, que dice "referenced by one or more announcements" cuando en realidad son reportes.

## Cómo verificar que no rompe nada
- Nuevo test en `ServiceQueriesJpaTest`: borrar `kine` (tiene reportes) lanza la excepción y Ana **sigue** teniendo especialidad.
- El test existente "borrar una especialidad la quita de usuarios y anuncios" tiene que seguir pasando (especialidad sin reportes).
- `ScheduleAndSpecialtyControllerTest` › "delete 204 404 y 409" sigue pasando.
- Prueba manual: repetir los pasos de arriba y verificar que el doctor conserva la especialidad.
