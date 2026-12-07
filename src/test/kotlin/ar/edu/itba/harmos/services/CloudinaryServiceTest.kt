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

class CloudinaryServiceTest {
    private val cloudName = "demo-cloud"
    private lateinit var service: CloudinaryService
    private lateinit var uploader: Uploader

    @BeforeEach
    fun setUp() {
        service = CloudinaryService(cloudName, "api-key", "api-secret")
        uploader = mock(Uploader::class.java)
        val cloudinary = mock(Cloudinary::class.java)
        `when`(cloudinary.uploader()).thenReturn(uploader)
        val realCloudinary = Cloudinary(mapOf("cloud_name" to cloudName, "api_key" to "k", "api_secret" to "s", "secure" to true))
        `when`(cloudinary.url()).thenAnswer { realCloudinary.url() }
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
            assertThat(params.value["folder"]).isEqualTo("harmos/announcements")
            assertThat(params.value["resource_type"]).isEqualTo("image")
            assertThat(params.value["crop"]).isEqualTo("limit")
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
                .hasMessageContaining("Error uploading image")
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
                .hasMessageContaining("Error uploading document")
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
        fun `deleteFileEnhanced returns false for a non-Cloudinary URL`() {
            assertThat(service.deleteFileEnhanced("https://example.com/foo.png")).isFalse
            verify(uploader, never()).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced image tries without extension first`() {
            `when`(uploader.destroy(eq("harmos/ann/foto"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            val ok = service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/v123/harmos/ann/foto.png", "image")

            assertThat(ok).isTrue
            verify(uploader, times(1)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced image falls back to the publicId with extension`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            `when`(uploader.destroy(eq("harmos/ann/foto.png"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/v1/harmos/ann/foto.png", "image")).isTrue
            verify(uploader, times(2)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced raw tries the full publicId first`() {
            `when`(uploader.destroy(eq("harmos/r/doc.pdf"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf")).isTrue
            verify(uploader, times(1)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced raw falls back to the publicId without extension`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            `when`(uploader.destroy(eq("harmos/r/doc"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf", "raw")).isTrue
        }

        @Test
        fun `deleteFileEnhanced tries the alternative resource type`() {
            val captor = mapCaptor()
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))

            val ok = service.deleteFileEnhanced("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf", "raw")

            assertThat(ok).isFalse
            verify(uploader, times(4)).destroy(anyString(), captor.capture())
            assertThat(captor.allValues.map { it["resource_type"] }).containsExactly("raw", "raw", "image", "image")
        }

        @Test
        fun `deleteFileEnhanced without extension makes only two attempts`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/harmos/ann/foto", "image")).isFalse
            verify(uploader, times(2)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced succeeds on the last attempt with the alternative type and extension`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            `when`(uploader.destroy(eq("harmos/ann/foto.png"), eq(mapOf("resource_type" to "raw")))).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/v1/harmos/ann/foto.png", "image")).isTrue
            verify(uploader, times(4)).destroy(anyString(), anyMap<Any, Any>())
        }
    }

    @Nested
    inner class UrlHelpers {
        @Test
        fun `extractPublicId with version`() {
            assertThat(service.extractPublicId("https://res.cloudinary.com/c/raw/upload/v1700000000/harmos/r/a_1.pdf"))
                .isEqualTo("harmos/r/a_1.pdf")
        }

        @Test
        fun `extractPublicId without version`() {
            assertThat(service.extractPublicId("https://res.cloudinary.com/c/image/upload/harmos/x/y.png"))
                .isEqualTo("harmos/x/y.png")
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
        fun `extractFilenameFromUrl combines both`() {
            assertThat(service.extractFilenameFromUrl("https://res.cloudinary.com/c/raw/upload/v1/harmos/r/plan_123.docx"))
                .isEqualTo("plan.docx")
        }

        @Test
        fun `getDownloadUrl detects image, raw and default`() {
            assertThat(service.getDownloadUrl("p/a_1.pdf", null, "https://res.cloudinary.com/c/image/upload/v1/p"))
                .isEqualTo("https://res.cloudinary.com/$cloudName/image/upload/fl_attachment/p/a_1.pdf?dl=a.pdf")
            assertThat(service.getDownloadUrl("p/a.pdf", "Custom.pdf", "https://res.cloudinary.com/c/raw/upload/v1/p"))
                .isEqualTo("https://res.cloudinary.com/$cloudName/raw/upload/fl_attachment/p/a.pdf?dl=Custom.pdf")
            assertThat(service.getDownloadUrl("p/a.pdf")).contains("/raw/upload/")
        }

        @Test
        fun `getDirectUrl uses the resource type of the original URL`() {
            assertThat(service.getDirectUrl("harmos/x", "https://res.cloudinary.com/c/image/upload/v1/harmos/x"))
                .contains("/image/upload/").contains("harmos/x")
            assertThat(service.getDirectUrl("harmos/x", "https://res.cloudinary.com/c/raw/upload/v1/harmos/x"))
                .contains("/raw/upload/")
            assertThat(service.getDirectUrl("harmos/x")).contains("/raw/upload/").startsWith("https://")
        }

        @Test
        fun `getTransformedImageUrl without dimensions returns the base URL`() {
            val url = service.getTransformedImageUrl("harmos/x")
            assertThat(url).contains(cloudName).doesNotContain("q_auto")
        }

        @Test
        fun `getTransformedImageUrl with width and height builds the transformation`() {
            assertThat(service.getTransformedImageUrl("harmos/x", 100, 50, "fit"))
                .isEqualTo("https://res.cloudinary.com/$cloudName/image/upload/q_auto,f_auto,c_fit,w_100,h_50/harmos/x")
            assertThat(service.getTransformedImageUrl("harmos/x", width = 100)).endsWith("c_fill,w_100/harmos/x")
            assertThat(service.getTransformedImageUrl("harmos/x", height = 70)).endsWith("c_fill,h_70/harmos/x")
        }

        @Test
        fun `getImageVariants returns the five sizes`() {
            val variants = service.getImageVariants("harmos/x")
            assertThat(variants.keys).containsExactlyInAnyOrder("thumbnail", "small", "medium", "large", "original")
            assertThat(variants["thumbnail"]).contains("w_150,h_150")
            assertThat(variants["large"]).contains("w_1200,h_900")
        }

        @Test
        fun `getSignedUrl and getSignedDownloadUrl build signed URLs`() {
            val signed = service.getSignedUrl("harmos/x")
            assertThat(signed).startsWith("https://").contains("/raw/upload/").contains("/s--")
            assertThat(service.getSignedDownloadUrl("harmos/x", "f.pdf", "image"))
                .contains("/image/upload/").endsWith("?fl_attachment=f.pdf")
        }

        @Test
        fun `getDocumentPreviewUrl and thumbnail use the requested page`() {
            assertThat(service.getDocumentPreviewUrl("p", "https://res.cloudinary.com/c/image/upload/v1/p", 3))
                .isEqualTo("https://res.cloudinary.com/$cloudName/image/upload/f_jpg,pg_3,w_800,h_600,c_fit/p")
            assertThat(service.getDocumentThumbnail("p", "https://res.cloudinary.com/c/raw/upload/v1/p", 2))
                .isEqualTo("https://res.cloudinary.com/$cloudName/raw/upload/f_jpg,pg_2,w_200,h_150,c_fit/p")
            assertThat(service.getDocumentPreviewUrl("p")).contains("/raw/upload/f_jpg,pg_1")
            assertThat(service.getDocumentThumbnail("p", "https://res.cloudinary.com/c/image/upload/p")).contains("/image/upload/")
        }

        @Test
        fun `getDocumentPages returns one entry per page`() {
            val pages = service.getDocumentPages("p", null, 3)
            assertThat(pages).hasSize(3)
            assertThat(pages.map { it["page"] }).containsExactly(1, 2, 3)
            assertThat(pages[1]["preview_url"] as String).contains("pg_2")
            assertThat(pages[2]["thumbnail_url"] as String).contains("pg_3,w_200")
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
