# 09 · La rama "Token expired" nunca se ejecuta

**Prioridad:** Baja · **Riesgo del arreglo:** Bajo · **Archivo:** `security/AuthorizationFilter.kt:38` y `:62`

## Qué pasa
`doFilterInternal` tiene un `catch (e: ExpiredJwtException)` que responde "Token expired", pero nunca se ejecuta. Con un token vencido, el usuario recibe el 401 genérico del entry point ("Unauthorized: ...").

No afecta al usuario: igual recibe 401 y la web lo manda al login. Es código muerto, y el informe de la tesis no debería describir el mensaje "Token expired" como algo que pasa.

## Cómo se reproduce
Test: `AuthFiltersIntegrationTest` › "token vencido responde 401" (comentado en el test).

## Causa
`authenticate()` tiene su propio `try/catch (e: Exception)` que atrapa la `ExpiredJwtException` y devuelve `null`.

## Arreglo propuesto
Dejar que `ExpiredJwtException` salga de `authenticate()`:
```kotlin
} catch (e: ExpiredJwtException) {
    throw e
} catch (e: Exception) {
    return null
}
```
Así el usuario recibe "Token expired" con 401. Antes, revisar si la web hace algo distinto según el texto del 401 (por ejemplo, el interceptor de `src/api/api.js`). Si no hace nada distinto, también se puede borrar la rama muerta y no tocar nada más.

## Cómo verificar que no rompe nada
- Cambiar "token vencido responde 401" para que espere el texto "Token expired".
- Los demás tests de `AuthFiltersIntegrationTest` (token basura, otra clave, sin roles) siguen respondiendo 401.
- Prueba manual: dejar vencer la sesión en la web (30 minutos) y verificar que vuelve al login.
