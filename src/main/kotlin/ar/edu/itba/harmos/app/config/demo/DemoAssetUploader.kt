package ar.edu.itba.harmos.app.config.demo

import ar.edu.itba.harmos.services.CloudinaryService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.multipart.MultipartFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Sube a Cloudinary los archivos de demo empaquetados en el classpath (src/main/resources/demo).
 * Nunca lanza: si el recurso no existe o la subida falla, registra el error y devuelve null,
 * para que la carga de datos no impida que arranque la API.
 */
@Component
class DemoAssetUploader(private val cloudinaryService: CloudinaryService) {

    private val logger = LoggerFactory.getLogger(DemoAssetUploader::class.java)

    fun uploadImage(resourcePath: String, folder: String): String? =
        upload(resourcePath) { cloudinaryService.uploadImage(it, folder) }

    fun uploadDocument(resourcePath: String, folder: String): String? =
        upload(resourcePath) { cloudinaryService.uploadDocument(it, folder) }

    private fun upload(resourcePath: String, send: (MultipartFile) -> String): String? {
        val bytes = javaClass.classLoader.getResourceAsStream(resourcePath)?.use { it.readBytes() }
        if (bytes == null) {
            logger.error("Demo resource not found on classpath: $resourcePath")
            return null
        }
        return try {
            send(ClasspathMultipartFile(resourcePath.substringAfterLast('/'), bytes))
        } catch (e: Exception) {
            logger.error("Could not upload demo resource $resourcePath: ${e.message}")
            null
        }
    }

    private class ClasspathMultipartFile(private val filename: String, private val content: ByteArray) : MultipartFile {
        override fun getName(): String = "file"
        override fun getOriginalFilename(): String = filename
        override fun getContentType(): String = when (filename.substringAfterLast('.').lowercase()) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "application/octet-stream"
        }
        override fun isEmpty(): Boolean = content.isEmpty()
        override fun getSize(): Long = content.size.toLong()
        override fun getBytes(): ByteArray = content
        override fun getInputStream(): InputStream = ByteArrayInputStream(content)
        override fun transferTo(dest: File) { dest.writeBytes(content) }
    }
}
