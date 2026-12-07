# 08 · `DELETE /announcements/{id}/files` borra antes de validar

**Prioridad:** Baja (la web no usa este endpoint) · **Riesgo del arreglo:** Bajo · **Archivo:** `app/controller/AnnouncementController.kt:299`

## Qué pasa
1. Con un `type` que no es `image` ni `file`, el archivo **ya se borró** de Cloudinary (como `raw`) cuando el endpoint responde 400. El anuncio sigue apuntando a un archivo que ya no existe.
2. No se verifica que `fileUrl` sea de ese anuncio: un admin podría borrar cualquier archivo de Cloudinary pasando otro id de anuncio. Es solo para admin, así que el riesgo es menor.

## Cómo se reproduce
Test: `AnnouncementControllerTest` › "deleteFile con tipo inválido borra en Cloudinary antes de responder 400 (bug conocido)".

## Causa
El orden del método: primero `deleteFileEnhanced`, después el `when (type)`.

## Arreglo propuesto
```kotlin
val list = when (type) {
    "image" -> announcement.images
    "file" -> announcement.files
    else -> return ResponseEntity(mapOf("error" to "Tipo de archivo inválido"), HttpStatus.BAD_REQUEST)
}
if (!list.contains(fileUrl)) {
    return ResponseEntity(mapOf("error" to "El archivo no pertenece al anuncio"), HttpStatus.NOT_FOUND)
}
val deleted = cloudinaryService.deleteFileEnhanced(fileUrl, if (type == "image") "image" else "raw")
if (!deleted) return ResponseEntity(..., HttpStatus.NOT_FOUND)
list.remove(fileUrl)
announcementService.updateAnnouncementFiles(announcement)
```

## Cómo verificar que no rompe nada
- Cambiar el test "(bug conocido)" para que verifique `never()` en `deleteFileEnhanced`.
- Nuevo test: `fileUrl` que no es del anuncio → 404 sin llamar a Cloudinary.
- El test "deleteFile 404 si Cloudinary no lo pudo borrar" usa una imagen que está en el anuncio: sigue pasando.
- Los demás tests de `AnnouncementControllerTest › Files` siguen pasando.
