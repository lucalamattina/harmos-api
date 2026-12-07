# 05 · Archivos huérfanos en Cloudinary al fallar la creación de un reporte

**Prioridad:** Media · **Riesgo del arreglo:** Medio · **Archivo:** `app/controller/ReportController.kt:146`

## Qué pasa
`POST /reports` sube el archivo a Cloudinary **antes** de comprobar que el paciente y la especialidad existen y que el doctor tiene permiso. Si después responde 400 ("Paciente o especialidad no encontrados") o 403 (doctor sin acceso), el archivo queda subido y ningún reporte lo referencia.

## Cómo se reproduce
Con un doctor que no atiende al paciente, crear un reporte con archivo: responde 403 y el archivo aparece en la carpeta `harmos/reports` de Cloudinary.

No hay test "(bug conocido)" para este caso.

## Causa
El orden en `createReport`: `uploadReportFile(...)` y después `reportService.createReportWithFile(...)`, que es donde se valida.

## Arreglo propuesto
La opción con menos cambios es compensar: si la creación falla, borrar lo que se subió.

```kotlin
val fileUrl = uploadReportFile(file, isImage)
try {
    val report = reportService.createReportWithFile(request, appUser, fileUrl)
    if (report == null) {
        cloudinaryService.deleteFileEnhanced(fileUrl, if (isImage) "image" else "raw")
        return ResponseEntity(... BAD_REQUEST)
    }
    ...
} catch (e: IllegalAccessException) {
    cloudinaryService.deleteFileEnhanced(fileUrl, if (isImage) "image" else "raw")
    ...
}
```

La alternativa más limpia (validar paciente, especialidad y permisos antes de subir) mueve lógica del service al controller y cambia más código: dejarla para más adelante.

Riesgo medio porque toca el flujo principal de reportes.

## Cómo verificar que no rompe nada
- Nuevos tests en `ReportControllerTest`: cuando `createReportWithFile` devuelve null o lanza `IllegalAccessException`, se llama a `deleteFileEnhanced` con la URL subida; cuando funciona, **no** se llama.
- Todos los tests de `ReportControllerTest` y `ReportControllerCrudTest` siguen pasando.
- Prueba manual: crear un reporte válido desde la web (se ve el archivo) y uno con un doctor sin acceso (no queda archivo en Cloudinary).
