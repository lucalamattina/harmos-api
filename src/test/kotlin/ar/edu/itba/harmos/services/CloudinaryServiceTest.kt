package ar.edu.itba.harmos.services

import com.cloudinary.Cloudinary
import com.cloudinary.Uploader
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.any
import org.mockito.Mockito.anyMap
import org.mockito.Mockito.anyString
import org.mockito.Mockito.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.mock.web.MockMultipartFile
import java.io.IOException
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class CloudinaryServiceTest {
    private val cloudName = "demo-cloud"
    private lateinit var service: CloudinaryService
    private lateinit var uploader: Uploader
    private val now = Instant.parse("2026-12-07T12:00:00Z")

    @BeforeEach
    fun setUp() {
        service = CloudinaryService(cloudName, "api-key", "api-secret")
        service.clock = Clock.fixed(now, ZoneOffset.UTC)
        uploader = mock(Uploader::class.java)
        val cloudinary = mock(Cloudinary::class.java)
        `when`(cloudinary.uploader()).thenReturn(uploader)
        val realCloudinary = Cloudinary(mapOf("cloud_name" to cloudName, "api_key" to "k", "api_secret" to "s", "secure" to true))
        `when`(cloudinary.url()).thenAnswer { realCloudinary.url() }
        `when`(cloudinary.privateDownload(anyString(), anyString(), anyMap<String, Any>())).thenAnswer {
            @Suppress("UNCHECKED_CAST")
            realCloudinary.privateDownload(it.getArgument(0), it.getArgument(1), it.getArgument(2) as Map<String, Any>)
        }
        val field = CloudinaryService::class.java.getDeclaredField("cloudinary\$delegate")
        field.isAccessible = true
        field.set(service, lazyOf(cloudinary))
    }

    private fun image(name: String = "foto.png", type: String = "image/png", size: Int = 1024) =
        MockMultipartFile("file", name, type, ByteArray(size) { 1 })

    private fun document(name: String = "informe.pdf", type: String = "application/pdf", size: Int = 1024) =
        MockMultipartFile("file", name, type, ByteArray(size) { 1 })

    @Suppress("UNCHECKED_CAST")
    private fun mapCaptor(): ArgumentCaptor<Map<String, Any>> =
        ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>

    @Nested
    inner class Validation {
        @Test
        fun `isValidImage accepts a small named png`() {
            assertThat(service.isValidImage(image())).isTrue
        }

        @Test
        fun `isValidImage rejects an empty file`() {
            assertThat(service.isValidImage(MockMultipartFile("file", "a.png", "image/png", ByteArray(0)))).isFalse
        }

        @Test
        fun `isValidImage rejects a disallowed content type`() {
            assertThat(service.isValidImage(image(type = "image/svg+xml"))).isFalse
        }

        @Test
        fun `isValidImage rejects images over 10MB`() {
            assertThat(service.isValidImage(image(size = 10 * 1024 * 1024 + 1))).isFalse
        }

        @Test
        fun `isValidImage accepts exactly 10MB`() {
            assertThat(service.isValidImage(image(size = 10 * 1024 * 1024))).isTrue
        }

        @Test
        fun `isValidImage rejects a blank filename`() {
            assertThat(service.isValidImage(image(name = "  "))).isFalse
        }

        @Test
        fun `isValidDocument accepts a pdf`() {
            assertThat(service.isValidDocument(document())).isTrue
        }

        @Test
        fun `isValidDocument accepts a docx with uppercase extension`() {
            val docx = document(
                name = "Informe.DOCX",
                type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
            assertThat(service.isValidDocument(docx)).isTrue
        }

        @Test
        fun `isValidDocument requires both a valid content type and extension`() {
            assertThat(service.isValidDocument(document(name = "informe.exe"))).isFalse
            assertThat(service.isValidDocument(document(type = "application/x-msdownload"))).isFalse
        }

        @Test
        fun `isValidDocument rejects documents over 50MB`() {
            assertThat(service.isValidDocument(document(size = 50 * 1024 * 1024 + 1))).isFalse
        }

        @Test
        fun `isValidDocument rejects an empty file`() {
            assertThat(service.isValidDocument(MockMultipartFile("file", "a.pdf", "application/pdf", ByteArray(0)))).isFalse
        }
    }

    @Nested
    inner class Uploads {
        @Test
        fun `uploadImage uploads to the harmos folder and returns secure_url`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "https://cdn/img.png"))

            val url = service.uploadImage(image(), "announcements")

            assertThat(url).isEqualTo("https://cdn/img.png")
            val params = mapCaptor()
            verify(uploader).upload(any(), params.capture())
            assertThat(params.value["public_id"] as String).startsWith("harmos/announcements/")
            assertThat(params.value).doesNotContainKey("folder")
            assertThat(params.value["resource_type"]).isEqualTo("image")
            assertThat(params.value["crop"]).isEqualTo("limit")
        }

        @Test
        fun `uploadImage uploads as authenticated with the original filename`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            service.uploadImage(image(name = "Jornada.png"), "announcements")

            val params = mapCaptor()
            verify(uploader).upload(any(), params.capture())
            assertThat(params.value["type"]).isEqualTo("authenticated")
            assertThat(params.value["filename_override"]).isEqualTo("Jornada.png")
            assertThat(params.value).doesNotContainKey("access_mode")
        }

        @Test
        fun `uploadImage keeps the file name in the public_id`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            service.uploadImage(image(name = "jornada-juego.png"), "reports")

            val params = mapCaptor()
            verify(uploader).upload(any(), params.capture())
            val publicId = params.value["public_id"] as String
            assertThat(publicId).matches("harmos/reports/jornada-juego_\\d+")
            assertThat(service.extractFilenameFromUrl("https://res.cloudinary.com/c/image/authenticated/s--x--/v1/$publicId.png"))
                .isEqualTo("jornada-juego.png")
        }

        @Test
        fun `uploads replace accented letters with plain ones`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            service.uploadImage(image(name = "Evaluación.png"), "reports")
            service.uploadDocument(document(name = "Año.pdf"), "reports")

            val params = mapCaptor()
            verify(uploader, times(2)).upload(any(), params.capture())
            assertThat(params.allValues[0]["public_id"] as String).startsWith("harmos/reports/Evaluacion_")
            assertThat(params.allValues[1]["public_id"] as String).startsWith("harmos/reports/Ano_")
        }

        @Test
        fun `uploads use a generic name when no character is allowed`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            service.uploadImage(image(name = "¿?.png"), "reports")

            val params = mapCaptor()
            verify(uploader).upload(any(), params.capture())
            assertThat(params.value["public_id"] as String).startsWith("harmos/reports/archivo_")
        }

        @Test
        fun `uploads use the configured root folder`() {
            val scoped = CloudinaryService(cloudName, "k", "s", rootFolder = "harmos-prueba")
            val field = CloudinaryService::class.java.getDeclaredField("cloudinary\$delegate")
            field.isAccessible = true
            val cloudinary = mock(Cloudinary::class.java)
            `when`(cloudinary.uploader()).thenReturn(uploader)
            field.set(scoped, lazyOf(cloudinary))
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            scoped.uploadImage(image(), "announcements")
            scoped.uploadDocument(document(name = "a.pdf"), "reports")

            val params = mapCaptor()
            verify(uploader, times(2)).upload(any(), params.capture())
            assertThat(params.allValues[0]["public_id"] as String).startsWith("harmos-prueba/announcements/")
            assertThat(params.allValues[1]["public_id"] as String).startsWith("harmos-prueba/reports/a_")
        }

        @Test
        fun `uploadImage rejects invalid files without calling Cloudinary`() {
            assertThatThrownBy { service.uploadImage(document(), "announcements") }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("10MB")
            verify(uploader, never()).upload(any(), anyMap<Any, Any>())
        }

        @Test
        fun `uploadImage wraps IOException in RuntimeException`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenThrow(IOException("timeout"))

            assertThatThrownBy { service.uploadImage(image(), "x") }
                .isInstanceOf(RuntimeException::class.java)
                .hasMessageContaining("No se pudo subir la imagen")
                .hasCauseInstanceOf(IOException::class.java)
        }

        @Test
        fun `uploadDocument uploads as raw with a sanitized public_id and extension`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "https://cdn/raw/doc.pdf"))

            val url = service.uploadDocument(document(name = "Mi Informe (final)!.pdf"), "reports")

            assertThat(url).isEqualTo("https://cdn/raw/doc.pdf")
            val params = mapCaptor()
            verify(uploader).upload(any(), params.capture())
            assertThat(params.value["resource_type"]).isEqualTo("raw")
            assertThat(params.value["format"]).isEqualTo("pdf")
            assertThat(params.value["public_id"] as String)
                .startsWith("harmos/reports/MiInformefinal_")
                .endsWith(".pdf")
        }

        @Test
        fun `uploadDocument uploads as authenticated with the original filename`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            service.uploadDocument(document(name = "Mi Informe.pdf"), "reports")

            val params = mapCaptor()
            verify(uploader).upload(any(), params.capture())
            assertThat(params.value["type"]).isEqualTo("authenticated")
            assertThat(params.value["filename_override"]).isEqualTo("Mi Informe.pdf")
            assertThat(params.value).doesNotContainKey("access_mode")
        }

        @Test
        fun `uploadDocument rejects invalid files`() {
            assertThatThrownBy { service.uploadDocument(image(), "reports") }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("50MB")
        }

        @Test
        fun `uploadDocument wraps IOException in RuntimeException`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenThrow(IOException("boom"))

            assertThatThrownBy { service.uploadDocument(document(), "reports") }
                .isInstanceOf(RuntimeException::class.java)
                .hasMessageContaining("No se pudo subir el documento")
        }

        @Test
        fun `uploadFiles routes by the requested type`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            assertThat(service.uploadFiles(listOf(image(), image()), "f", "image")).containsExactly("u", "u")
            assertThat(service.uploadFiles(listOf(document()), "f", "document")).containsExactly("u")
            assertThat(service.uploadFiles(listOf(image(), document()), "f", "auto")).hasSize(2)

            val params = mapCaptor()
            verify(uploader, times(5)).upload(any(), params.capture())
            assertThat(params.allValues.map { it["resource_type"] })
                .containsExactly("image", "image", "raw", "image", "raw")
        }

        @Test
        fun `uploadFiles with an empty list uploads nothing`() {
            assertThat(service.uploadFiles(emptyList(), "f")).isEmpty()
            verify(uploader, never()).upload(any(), anyMap<Any, Any>())
        }
    }

    @Nested
    inner class Deletion {
        @Test
        fun `deleteFile returns true when Cloudinary answers ok`() {
            `when`(uploader.destroy(eq("harmos/a/b"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))
            assertThat(service.deleteFile("harmos/a/b", "raw")).isTrue
        }

        @Test
        fun `deleteFile returns false when Cloudinary answers not found`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            assertThat(service.deleteFile("x")).isFalse
        }

        @Test
        fun `deleteFile swallows exceptions and returns false`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenThrow(IOException("network"))
            assertThat(service.deleteFile("x")).isFalse
        }

        @Test
        fun `deleteFile destroys the authenticated asset and invalidates the CDN`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            service.deleteFile("harmos/r/doc.pdf", "raw")

            val captor = mapCaptor()
            verify(uploader).destroy(eq("harmos/r/doc.pdf"), captor.capture())
            assertThat(captor.value).isEqualTo(mapOf("resource_type" to "raw", "type" to "authenticated", "invalidate" to true))
        }

        @Test
        fun `deleteByUrl returns false for a non-Cloudinary URL`() {
            assertThat(service.deleteByUrl("https://example.com/foo.png")).isFalse
            verify(uploader, never()).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteByUrl destroys an authenticated image by its public_id without extension`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            val ok = service.deleteByUrl("https://res.cloudinary.com/c/image/authenticated/s--AbC123_-x--/v123/harmos/ann/foto.png")

            assertThat(ok).isTrue
            val captor = mapCaptor()
            verify(uploader, times(1)).destroy(eq("harmos/ann/foto"), captor.capture())
            assertThat(captor.value["resource_type"]).isEqualTo("image")
            assertThat(captor.value["type"]).isEqualTo("authenticated")
            assertThat(captor.value["invalidate"]).isEqualTo(true)
        }

        @Test
        fun `deleteByUrl destroys a raw document by its full public_id`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteByUrl("https://res.cloudinary.com/c/raw/authenticated/s--xyz--/v9/harmos/r/doc_1.pdf")).isTrue

            val captor = mapCaptor()
            verify(uploader, times(1)).destroy(eq("harmos/r/doc_1.pdf"), captor.capture())
            assertThat(captor.value["resource_type"]).isEqualTo("raw")
            assertThat(captor.value["type"]).isEqualTo("authenticated")
        }

        @Test
        fun `deleteByUrl keeps the delivery type of assets uploaded before the migration`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            service.deleteByUrl("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf")

            val captor = mapCaptor()
            verify(uploader).destroy(eq("harmos/r/doc.pdf"), captor.capture())
            assertThat(captor.value["type"]).isEqualTo("upload")
        }

        @Test
        fun `deleteByUrl makes a single attempt and reports failure`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))

            assertThat(service.deleteByUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v9/harmos/r/doc.pdf")).isFalse
            verify(uploader, times(1)).destroy(anyString(), anyMap<Any, Any>())
        }
    }

    @Nested
    inner class UrlHelpers {
        @Test
        fun `assetFromUrl parses an authenticated raw URL with signature and version`() {
            val asset = service.assetFromUrl("https://res.cloudinary.com/c/raw/authenticated/s--ZI1y57jH--/v1700000000/harmos/r/a_1.pdf")

            assertThat(asset).isEqualTo(CloudinaryAsset("harmos/r/a_1.pdf", "raw", "authenticated", "", "1700000000", "harmos/r/a_1.pdf"))
        }

        @Test
        fun `assetFromUrl parses an authenticated image URL and splits the format`() {
            val asset = service.assetFromUrl("https://res.cloudinary.com/c/image/authenticated/s--G7K-ov2x--/v42/harmos/ann/foto.png")!!

            assertThat(asset.publicId).isEqualTo("harmos/ann/foto")
            assertThat(asset.resourceType).isEqualTo("image")
            assertThat(asset.deliveryType).isEqualTo("authenticated")
            assertThat(asset.format).isEqualTo("png")
            assertThat(asset.version).isEqualTo("42")
        }

        @Test
        fun `assetFromUrl parses URLs without version or signature`() {
            assertThat(service.assetFromUrl("https://res.cloudinary.com/c/image/authenticated/s--x--/harmos/x/y.png")!!.publicId)
                .isEqualTo("harmos/x/y")
            assertThat(service.assetFromUrl("https://res.cloudinary.com/c/raw/upload/harmos/x/y.docx")!!.publicId)
                .isEqualTo("harmos/x/y.docx")
        }

        @Test
        fun `assetFromUrl ignores the query string`() {
            assertThat(service.assetFromUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v1/harmos/r/a.pdf?_a=123")!!.publicId)
                .isEqualTo("harmos/r/a.pdf")
        }

        @Test
        fun `assetFromUrl returns null for foreign or incomplete URLs`() {
            assertThat(service.assetFromUrl("https://example.com/foo")).isNull()
            assertThat(service.assetFromUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v1/")).isNull()
            assertThat(service.assetFromUrl("")).isNull()
        }

        @Test
        fun `resourceTypeOf uses the resource segment, not the delivery type`() {
            assertThat(service.resourceTypeOf("https://res.cloudinary.com/c/image/authenticated/s--x--/v1/harmos/a.png")).isEqualTo("image")
            assertThat(service.resourceTypeOf("https://res.cloudinary.com/c/image/upload/v1/harmos/a.png")).isEqualTo("image")
            assertThat(service.resourceTypeOf("https://res.cloudinary.com/c/raw/authenticated/s--x--/v1/harmos/a.pdf")).isEqualTo("raw")
            assertThat(service.resourceTypeOf("https://example.com/a.png")).isEqualTo("raw")
        }

        @Test
        fun `extractPublicId with version`() {
            assertThat(service.extractPublicId("https://res.cloudinary.com/c/raw/upload/v1700000000/harmos/r/a_1.pdf"))
                .isEqualTo("harmos/r/a_1.pdf")
        }

        @Test
        fun `extractPublicId drops the extension of images`() {
            assertThat(service.extractPublicId("https://res.cloudinary.com/c/image/upload/harmos/x/y.png"))
                .isEqualTo("harmos/x/y")
        }

        @Test
        fun `extractPublicId returns empty for a foreign URL`() {
            assertThat(service.extractPublicId("https://example.com/foo")).isEmpty()
        }

        @Test
        fun `extractFilenameFromPublicId strips the timestamp`() {
            assertThat(service.extractFilenameFromPublicId("harmos/reports/informe_1700000000000.pdf")).isEqualTo("informe.pdf")
        }

        @Test
        fun `extractFilenameFromPublicId without timestamp returns the name`() {
            assertThat(service.extractFilenameFromPublicId("harmos/reports/informe.pdf")).isEqualTo("informe.pdf")
        }

        @Test
        fun `extractFilenameFromUrl keeps the extension of images`() {
            assertThat(service.extractFilenameFromUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v1/harmos/r/plan_123.docx"))
                .isEqualTo("plan.docx")
            assertThat(service.extractFilenameFromUrl("https://res.cloudinary.com/c/image/authenticated/s--x--/v1/harmos/r/foto.png"))
                .isEqualTo("foto.png")
            assertThat(service.extractFilenameFromUrl("https://example.com/x")).isEmpty()
        }

        @Test
        fun `signedDeliveryUrl signs an authenticated image with the short signature`() {
            val url = service.signedDeliveryUrl("https://res.cloudinary.com/c/image/authenticated/s--old--/v42/harmos/ann/foto.png")

            assertThat(url).matches("https://res\\.cloudinary\\.com/$cloudName/image/authenticated/s--[A-Za-z0-9_-]{8}--/v42/harmos/ann/foto\\.png")
        }

        @Test
        fun `signedDeliveryUrl signs a raw document without adding a format`() {
            val url = service.signedDeliveryUrl("https://res.cloudinary.com/c/raw/authenticated/s--old--/v9/harmos/r/doc.pdf")

            assertThat(url).matches("https://res\\.cloudinary\\.com/$cloudName/raw/authenticated/s--[A-Za-z0-9_-]{8}--/v9/harmos/r/doc\\.pdf")
        }

        @Test
        fun `signedDeliveryUrl returns empty for a foreign URL`() {
            assertThat(service.signedDeliveryUrl("https://example.com/a.png")).isEmpty()
        }

        private fun query(url: String): Map<String, String> =
            URI(url).rawQuery.split("&").associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("="), "UTF-8") }

        @Test
        fun `expiringUrl builds a private download URL for a raw document that expires after the TTL`() {
            val url = service.expiringUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v9/harmos/r/doc_1.pdf")

            assertThat(url).startsWith("https://api.cloudinary.com/v1_1/$cloudName/raw/download?")
            val q = query(url)
            assertThat(q["public_id"]).isEqualTo("harmos/r/doc_1.pdf")
            assertThat(q["type"]).isEqualTo("authenticated")
            assertThat(q["expires_at"]).isEqualTo((now.epochSecond + 600).toString())
            assertThat(q).doesNotContainKey("format").doesNotContainKey("attachment").containsKey("signature")
        }

        @Test
        fun `expiringUrl with attachment asks for a download`() {
            val q = query(service.expiringUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v9/harmos/r/doc.pdf", attachment = true))

            assertThat(q["attachment"]).isEqualTo("true")
        }

        @Test
        fun `expiringUrl passes the format for images`() {
            val url = service.expiringUrl("https://res.cloudinary.com/c/image/authenticated/s--x--/v1/harmos/ann/foto.png")

            assertThat(url).contains("/image/download?")
            assertThat(query(url)["public_id"]).isEqualTo("harmos/ann/foto")
            assertThat(query(url)["format"]).isEqualTo("png")
        }

        @Test
        fun `expiringUrl uses the configured TTL`() {
            val shortLived = CloudinaryService(cloudName, "k", "s", downloadTtlSeconds = 60)
            shortLived.clock = Clock.fixed(now, ZoneOffset.UTC)

            val q = query(shortLived.expiringUrl("https://res.cloudinary.com/c/raw/authenticated/s--x--/v9/harmos/r/doc.pdf"))

            assertThat(q["expires_at"]).isEqualTo((now.epochSecond + 60).toString())
        }

        @Test
        fun `expiringUrl never falls back to the stored URL`() {
            assertThat(service.expiringUrl("https://example.com/doc.pdf")).isEmpty()
            assertThat(service.expiringUrl("")).isEmpty()
        }

        @Test
        fun `getDocumentType maps extensions`() {
            assertThat(service.getDocumentType("a.PDF")).isEqualTo("pdf")
            assertThat(service.getDocumentType("a.doc")).isEqualTo("word")
            assertThat(service.getDocumentType("a.docx")).isEqualTo("word")
            assertThat(service.getDocumentType("a.xlsx")).isEqualTo("excel")
            assertThat(service.getDocumentType("a.ppt")).isEqualTo("powerpoint")
            assertThat(service.getDocumentType("a.txt")).isEqualTo("text")
            assertThat(service.getDocumentType("sin-extension")).isEqualTo("document")
        }
    }
}
