# 04 · Login con campos vacíos o JSON inválido responde 500

**Prioridad:** Media · **Riesgo del arreglo:** Bajo (pero toca el login: probarlo bien) · **Archivo:** `security/AuthenticationFilter.kt:48`, `:59`, `:63`

## Qué pasa
`POST /authenticate` con email o clave vacíos, o con un body que no es JSON, responde 500 en lugar de 401 con el JSON de error habitual.

## Cómo se reproduce
```bash
curl -i -X POST localhost:8080/authenticate -H 'Content-Type: application/json' -d '{"email":"","password":""}'
```
Test: `AuthFiltersIntegrationTest` › "login con campos vacíos o JSON inválido propaga la excepción (bug conocido)".

## Causa
`attemptAuthentication` lanza `RuntimeException`. `UsernamePasswordAuthenticationFilter` solo atrapa `AuthenticationException` para llamar a `unsuccessfulAuthentication`; cualquier otra excepción se propaga.

## Arreglo propuesto
Lanzar subclases de `AuthenticationException`:

```kotlin
if (appUser.email.isBlank() || appUser.password.isBlank()) {
    throw BadCredentialsException("Email and password are required")
}
...
} catch (e: IOException) {
    throw AuthenticationServiceException("Invalid request format", e)
} catch (e: AuthenticationException) {
    throw e
} catch (e: Exception) {
    throw AuthenticationServiceException("Authentication failed", e)
}
```

Así todo pasa por `unsuccessfulAuthentication` y responde 401 con `{"error": "Authentication failed: ..."}`.

## Cómo verificar que no rompe nada
- Cambiar el test "(bug conocido)" para que espere `status().isUnauthorized` y el JSON de error.
- Los otros tests de `AuthFiltersIntegrationTest` (login correcto, clave incorrecta, usuario inexistente) siguen pasando.
- Prueba manual en la web: login correcto, login con clave incorrecta (mensaje de error) y login con campos vacíos.
