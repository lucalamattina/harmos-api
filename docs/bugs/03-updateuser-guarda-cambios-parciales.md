# 03 · `updateUser` guarda cambios aunque devuelva error

**Prioridad:** Media · **Riesgo del arreglo:** Bajo · **Archivo:** `services/AppUserService.kt:223`

## Qué pasa
Si se edita un usuario mandando nombre nuevo y una especialidad que no existe, el service devuelve `null` (el controller responde error), pero el nombre nuevo se guarda igual. El que llama cree que no se cambió nada.

Desde la web es poco probable, porque la especialidad se elige de una lista. Puede pasar si se borra la especialidad mientras otro admin está editando, o desde Postman.

## Cómo se reproduce
`PUT /users/{id}` con `{"firstName":"Anita","specialty":"No existe"}`: responde error, y al volver a leer el usuario se ve `firstName = "Anita"`.

Test: `ServiceQueriesJpaTest` › "updateUser con especialidad inexistente igual persiste el nombre (bug conocido)".

## Causa
El método es `@Transactional` y modifica la entidad administrada antes de validar la especialidad. El `return null` no hace rollback, así que Hibernate guarda los cambios al cerrar la transacción.

## Arreglo propuesto
Validar todo antes de tocar la entidad:

```kotlin
val user = appUserRepository.findById(id).orElse(null) ?: return null
val newSpecialty: Specialty? = editAppUserRequest.specialty?.let { name ->
    if (name.isBlank()) null
    else specialtyService.getSpecialtyByName(name.trim()) ?: return null
}
// recién acá: firstName/lastName/phone/specialty/roles
editAppUserRequest.specialty?.let { user.specialty = newSpecialty }
```

## Cómo verificar que no rompe nada
- Cambiar el test "(bug conocido)": después de `flush` + `clear`, `firstName` tiene que seguir siendo "Ana".
- `UserPatientSpecialtyServicesTest` › `updateUser ...` (tres tests) sigue pasando, incluido "con especialidad vacía la borra".
- `UserControllerTest` sigue pasando.
- Prueba manual: editar un usuario desde el Panel de admin cambiando nombre y especialidad; tiene que guardar ambos.
