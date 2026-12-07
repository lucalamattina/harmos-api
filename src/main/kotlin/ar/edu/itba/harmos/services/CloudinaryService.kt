package ar.edu.itba.harmos.services

import com.cloudinary.Cloudinary
import com.cloudinary.utils.ObjectUtils
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.io.IOException
import java.time.Clock

data class CloudinaryAsset(
    val publicId: String,
    val resourceType: String,
    val deliveryType: String,
    val format: String,
    val version: String?,
    val path: String
)

@Service
class CloudinaryService(
    @Value("\${cloudinary.cloud-name}") private val cloudName: String,
    @Value("\${cloudinary.api-key}") private val apiKey: String,
    @Value("\${cloudinary.api-secret}") private val apiSecret: String,
    @Value("\${cloudinary.root-folder:harmos}") private val rootFolder: String = "harmos",
    @Value("\${cloudinary.download-ttl-seconds:600}") private val downloadTtlSeconds: Long = 600
) {

    internal var clock: Clock = Clock.systemUTC()

    private val logger = LoggerFactory.getLogger(CloudinaryService::class.java)

    private val cloudinary: Cloudinary by lazy {
        Cloudinary(ObjectUtils.asMap(
            "cloud_name", cloudName,
            "api_key", apiKey,
            "api_secret", apiSecret,
            "secure", true
        ))
    }
    
    /**
     * Sube una imagen a Cloudinary con transformaciones automáticas
     * @param file archivo de imagen a subir
     * @param folder carpeta donde guardar (ej: "announcements", "reports")
     * @return URL de la imagen subida
     */
    fun uploadImage(file: MultipartFile, folder: String): String {
        if (!isValidImage(file)) {
            throw IllegalArgumentException("Archivo no válido. Solo se permiten imágenes menores a 10MB")
        }
        
        try {
            val uploadParams = ObjectUtils.asMap(
                "folder", "$rootFolder/$folder",
                "resource_type", "image",
                "type", AUTHENTICATED,
                "filename_override", file.originalFilename,
                "quality", "auto",
                "fetch_format", "auto",
                "width", 1200,
                "height", 800,
                "crop", "limit",
                "overwrite", true
            )
            
            val result = cloudinary.uploader().upload(file.bytes, uploadParams)
            return result["secure_url"] as String
        } catch (e: IOException) {
            throw RuntimeException("Error uploading image to Cloudinary", e)
        }
    }
    
    /**
     * Sube un documento a Cloudinary
     * @param file archivo de documento a subir
     * @param folder carpeta donde guardar
     * @return URL del documento subido
     */
    fun uploadDocument(file: MultipartFile, folder: String): String {
        if (!isValidDocument(file)) {
            throw IllegalArgumentException("Archivo no válido. Solo se permiten documentos menores a 50MB")
        }
        
        try {
            // Generar un public_id que incluya el nombre original del archivo
            val originalFilename = file.originalFilename ?: "unknown"
            val fileExtension = originalFilename.substringAfterLast(".", "").lowercase()
            val baseFilename = originalFilename.substringBeforeLast(".")
            val sanitizedBasename = baseFilename.replace(Regex("[^a-zA-Z0-9._-]"), "")
            val timestamp = System.currentTimeMillis()
            
            val uploadParams = ObjectUtils.asMap(
                "public_id", "$rootFolder/$folder/${sanitizedBasename}_$timestamp.$fileExtension",
                "resource_type", "raw",
                "format", fileExtension,
                "overwrite", false,
                "use_filename", true,
                "unique_filename", false,
                "type", AUTHENTICATED,
                "filename_override", originalFilename
            )
            
            val result = cloudinary.uploader().upload(file.bytes, uploadParams)
            return result["secure_url"] as String
        } catch (e: IOException) {
            throw RuntimeException("Error uploading document to Cloudinary", e)
        }
    }
    
    /**
     * Sube múltiples archivos
     */
    fun uploadFiles(files: List<MultipartFile>, folder: String, type: String = "document"): List<String> {
        return files.map { file ->
            when (type) {
                "image" -> uploadImage(file, folder)
                "document" -> uploadDocument(file, folder)
                else -> if (isValidImage(file)) uploadImage(file, folder) else uploadDocument(file, folder)
            }
        }
    }
    
    fun deleteFile(publicId: String, resourceType: String = "image", deliveryType: String = AUTHENTICATED): Boolean {
        return try {
            val result = cloudinary.uploader().destroy(publicId, ObjectUtils.asMap(
                "resource_type", resourceType,
                "type", deliveryType,
                "invalidate", true
            ))
            logger.debug("deleteFile - publicId={} resourceType={} type={} -> {}", publicId, resourceType, deliveryType, result)
            result["result"] == "ok"
        } catch (e: Exception) {
            logger.error("deleteFile - failed for publicId={}", publicId, e)
            false
        }
    }

    fun deleteByUrl(url: String): Boolean {
        val asset = assetFromUrl(url)
        if (asset == null) {
            logger.warn("deleteByUrl - not a Cloudinary asset URL: {}", url)
            return false
        }
        val deleted = deleteFile(asset.publicId, asset.resourceType, asset.deliveryType)
        if (!deleted) {
            logger.warn("deleteByUrl - Cloudinary did not delete {} ({}/{})", asset.publicId, asset.resourceType, asset.deliveryType)
        }
        return deleted
    }

    fun assetFromUrl(url: String): CloudinaryAsset? {
        val match = ASSET_URL.matchEntire(url.substringBefore('?').substringBefore('#')) ?: return null
        val (resourceType, deliveryType, rest) = match.destructured
        val withoutSignature = rest.replace(SIGNATURE_PREFIX, "")
        val versionMatch = VERSION_PREFIX.find(withoutSignature)
        val version = versionMatch?.groupValues?.get(1)
        val path = if (versionMatch != null) withoutSignature.substring(versionMatch.range.last + 1) else withoutSignature
        if (path.isBlank()) return null
        val lastSegment = path.substringAfterLast('/')
        return if (resourceType != "raw" && lastSegment.contains('.')) {
            CloudinaryAsset(path.substringBeforeLast('.'), resourceType, deliveryType, lastSegment.substringAfterLast('.'), version, path)
        } else {
            CloudinaryAsset(path, resourceType, deliveryType, "", version, path)
        }
    }

    fun resourceTypeOf(url: String): String = assetFromUrl(url)?.resourceType ?: "raw"

    fun extractPublicId(url: String): String = assetFromUrl(url)?.publicId ?: ""

    fun extractFilenameFromPublicId(publicId: String): String {
        val filename = publicId.substringAfterLast("/")
        val match = """^(.+)_\d+(\..+)$""".toRegex().find(filename) ?: return filename
        return match.groupValues[1] + match.groupValues[2]
    }

    fun extractFilenameFromUrl(url: String): String =
        assetFromUrl(url)?.let { extractFilenameFromPublicId(it.path) } ?: ""

    fun signedDeliveryUrl(storedUrl: String): String {
        val asset = assetFromUrl(storedUrl) ?: return ""
        val url = cloudinary.url()
            .type(asset.deliveryType)
            .resourceType(asset.resourceType)
            .signed(true)
        if (asset.version != null) url.version(asset.version)
        if (asset.format.isNotEmpty()) url.format(asset.format)
        return url.generate(asset.publicId) ?: ""
    }

    fun expiringUrl(storedUrl: String, attachment: Boolean = false): String {
        val asset = assetFromUrl(storedUrl) ?: return ""
        val options = mutableMapOf<String, Any>(
            "type" to asset.deliveryType,
            "resource_type" to asset.resourceType,
            "expires_at" to clock.instant().epochSecond + downloadTtlSeconds
        )
        if (attachment) options["attachment"] = true
        return cloudinary.privateDownload(asset.publicId, asset.format, options) ?: ""
    }
    /**
     * Verifica si un archivo es una imagen válida
     */
    fun isValidImage(file: MultipartFile): Boolean {
        val allowedTypes = listOf("image/jpeg", "image/jpg", "image/png", "image/gif", "image/webp", "image/bmp")
        return !file.isEmpty && 
               file.contentType in allowedTypes && 
               file.size <= 10 * 1024 * 1024 && // Max 10MB
               !file.originalFilename.isNullOrBlank()
    }
    
    /**
     * Verifica si un archivo es un documento válido
     */
    fun isValidDocument(file: MultipartFile): Boolean {
        val allowedTypes = listOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        )
        
        // Validar por content-type
        val contentTypeValid = file.contentType in allowedTypes
        
        // Validar por extensión como fallback
        val filename = file.originalFilename?.lowercase() ?: ""
        val allowedExtensions = listOf(".pdf", ".doc", ".docx", ".txt", ".xls", ".xlsx", ".ppt", ".pptx")
        val extensionValid = allowedExtensions.any { filename.endsWith(it) }
        
        return !file.isEmpty &&
               (contentTypeValid && extensionValid) && // Both content-type AND extension must be valid
               file.size <= 50 * 1024 * 1024 && // Max 50MB
               !file.originalFilename.isNullOrBlank()
    }

    /**
     * Detecta el tipo de documento basado en la extensión
     */
    fun getDocumentType(filename: String): String {
        val extension = filename.substringAfterLast(".", "").lowercase()
        return when (extension) {
            "pdf" -> "pdf"
            "doc", "docx" -> "word"
            "xls", "xlsx" -> "excel"
            "ppt", "pptx" -> "powerpoint"
            "txt" -> "text"
            else -> "document"
        }
    }

    companion object {
        const val AUTHENTICATED = "authenticated"
        private val ASSET_URL = """^https?://[^/]+/[^/]+/(image|raw|video)/(upload|authenticated|private)/(.+)$""".toRegex()
        private val SIGNATURE_PREFIX = """^s--[^/]+--/""".toRegex()
        private val VERSION_PREFIX = """^v(\d+)/""".toRegex()
    }
}
