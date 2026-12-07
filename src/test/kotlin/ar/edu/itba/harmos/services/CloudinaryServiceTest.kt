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

    /**
     * El cliente de Cloudinary es un `by lazy` privado. Para no tocar código de producción
     * reemplazamos el delegate por uno que devuelve un mock, así ningún test sale a la red.
     */
    @BeforeEach
    fun setUp() {
        service = CloudinaryService(cloudName, "api-key", "api-secret")
        uploader = mock(Uploader::class.java)
        val cloudinary = mock(Cloudinary::class.java)
        `when`(cloudinary.uploader()).thenReturn(uploader)
        // url() se usa en métodos que solo arman strings: usamos una instancia real sin red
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

    // ───────────────────────── validación ─────────────────────────

    @Nested
    inner class Validation {
        @Test
        fun `isValidImage acepta png chico con nombre`() {
            assertThat(service.isValidImage(image())).isTrue
        }

        @Test
        fun `isValidImage rechaza archivo vacio`() {
            assertThat(service.isValidImage(MockMultipartFile("file", "a.png", "image/png", ByteArray(0)))).isFalse
        }

        @Test
        fun `isValidImage rechaza content type no permitido`() {
            assertThat(service.isValidImage(image(type = "image/svg+xml"))).isFalse
        }

        @Test
        fun `isValidImage rechaza imagenes de mas de 10MB`() {
            assertThat(service.isValidImage(image(size = 10 * 1024 * 1024 + 1))).isFalse
        }

        @Test
        fun `isValidImage acepta exactamente 10MB`() {
            assertThat(service.isValidImage(image(size = 10 * 1024 * 1024))).isTrue
        }

        @Test
        fun `isValidImage rechaza nombre en blanco`() {
            assertThat(service.isValidImage(image(name = "  "))).isFalse
        }

        @Test
        fun `isValidDocument acepta pdf`() {
            assertThat(service.isValidDocument(document())).isTrue
        }

        @Test
        fun `isValidDocument acepta docx con extension en mayusculas`() {
            val docx = document(
                name = "Informe.DOCX",
                type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
            assertThat(service.isValidDocument(docx)).isTrue
        }

        @Test
        fun `isValidDocument exige content type y extension validos a la vez`() {
            assertThat(service.isValidDocument(document(name = "informe.exe"))).isFalse
            assertThat(service.isValidDocument(document(type = "application/x-msdownload"))).isFalse
        }

        @Test
        fun `isValidDocument rechaza documentos de mas de 50MB`() {
            assertThat(service.isValidDocument(document(size = 50 * 1024 * 1024 + 1))).isFalse
        }

        @Test
        fun `isValidDocument rechaza archivo vacio`() {
            assertThat(service.isValidDocument(MockMultipartFile("file", "a.pdf", "application/pdf", ByteArray(0)))).isFalse
        }
    }

    // ───────────────────────── uploads ─────────────────────────

    @Nested
    inner class Uploads {
        @Test
        fun `uploadImage sube a la carpeta harmos y devuelve secure_url`() {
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
        fun `uploadImage rechaza archivos invalidos sin llamar a Cloudinary`() {
            assertThatThrownBy { service.uploadImage(document(), "announcements") }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("10MB")
            verify(uploader, never()).upload(any(), anyMap<Any, Any>())
        }

        @Test
        fun `uploadImage envuelve IOException en RuntimeException`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenThrow(IOException("timeout"))

            assertThatThrownBy { service.uploadImage(image(), "x") }
                .isInstanceOf(RuntimeException::class.java)
                .hasMessageContaining("Error uploading image")
                .hasCauseInstanceOf(IOException::class.java)
        }

        @Test
        fun `uploadDocument sube como raw con public_id saneado y extension`() {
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
        fun `uploadDocument rechaza archivos invalidos`() {
            assertThatThrownBy { service.uploadDocument(image(), "reports") }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("50MB")
        }

        @Test
        fun `uploadDocument envuelve IOException en RuntimeException`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenThrow(IOException("boom"))

            assertThatThrownBy { service.uploadDocument(document(), "reports") }
                .isInstanceOf(RuntimeException::class.java)
                .hasMessageContaining("Error uploading document")
        }

        @Test
        fun `uploadFiles enruta segun el tipo pedido`() {
            `when`(uploader.upload(any(), anyMap<Any, Any>())).thenReturn(mapOf("secure_url" to "u"))

            assertThat(service.uploadFiles(listOf(image(), image()), "f", "image")).containsExactly("u", "u")
            assertThat(service.uploadFiles(listOf(document()), "f", "document")).containsExactly("u")
            // tipo "auto": detecta imagen vs documento
            assertThat(service.uploadFiles(listOf(image(), document()), "f", "auto")).hasSize(2)

            val params = mapCaptor()
            verify(uploader, times(5)).upload(any(), params.capture())
            assertThat(params.allValues.map { it["resource_type"] })
                .containsExactly("image", "image", "raw", "image", "raw")
        }

        @Test
        fun `uploadFiles con lista vacia no sube nada`() {
            assertThat(service.uploadFiles(emptyList(), "f")).isEmpty()
            verify(uploader, never()).upload(any(), anyMap<Any, Any>())
        }
    }

    // ───────────────────────── borrado ─────────────────────────

    @Nested
    inner class Deletion {
        @Test
        fun `deleteFile devuelve true cuando Cloudinary responde ok`() {
            `when`(uploader.destroy(eq("harmos/a/b"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))
            assertThat(service.deleteFile("harmos/a/b", "raw")).isTrue
        }

        @Test
        fun `deleteFile devuelve false cuando Cloudinary responde not found`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            assertThat(service.deleteFile("x")).isFalse
        }

        @Test
        fun `deleteFile traga excepciones y devuelve false`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenThrow(IOException("network"))
            assertThat(service.deleteFile("x")).isFalse
        }

        @Test
        fun `deleteFileEnhanced devuelve false si la URL no es de Cloudinary`() {
            assertThat(service.deleteFileEnhanced("https://example.com/foo.png")).isFalse
            verify(uploader, never()).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced imagen prueba primero sin extension`() {
            `when`(uploader.destroy(eq("harmos/ann/foto"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            val ok = service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/v123/harmos/ann/foto.png", "image")

            assertThat(ok).isTrue
            verify(uploader, times(1)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced imagen cae al publicId con extension`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            `when`(uploader.destroy(eq("harmos/ann/foto.png"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/v1/harmos/ann/foto.png", "image")).isTrue
            verify(uploader, times(2)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced raw prueba el publicId completo primero`() {
            `when`(uploader.destroy(eq("harmos/r/doc.pdf"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf")).isTrue
            verify(uploader, times(1)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced raw cae al publicId sin extension`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            `when`(uploader.destroy(eq("harmos/r/doc"), anyMap<Any, Any>())).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf", "raw")).isTrue
        }

        @Test
        fun `deleteFileEnhanced prueba el resource type alternativo`() {
            val captor = mapCaptor()
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))

            val ok = service.deleteFileEnhanced("https://res.cloudinary.com/c/raw/upload/v9/harmos/r/doc.pdf", "raw")

            assertThat(ok).isFalse
            // raw completo, raw sin ext, image sin ext, image con ext
            verify(uploader, times(4)).destroy(anyString(), captor.capture())
            assertThat(captor.allValues.map { it["resource_type"] }).containsExactly("raw", "raw", "image", "image")
        }

        @Test
        fun `deleteFileEnhanced sin extension hace solo dos intentos`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/harmos/ann/foto", "image")).isFalse
            verify(uploader, times(2)).destroy(anyString(), anyMap<Any, Any>())
        }

        @Test
        fun `deleteFileEnhanced alternativo con extension tiene exito al ultimo intento`() {
            `when`(uploader.destroy(anyString(), anyMap<Any, Any>())).thenReturn(mapOf("result" to "not found"))
            `when`(uploader.destroy(eq("harmos/ann/foto.png"), eq(mapOf("resource_type" to "raw")))).thenReturn(mapOf("result" to "ok"))

            assertThat(service.deleteFileEnhanced("https://res.cloudinary.com/c/image/upload/v1/harmos/ann/foto.png", "image")).isTrue
            verify(uploader, times(4)).destroy(anyString(), anyMap<Any, Any>())
        }
    }

    // ───────────────────────── helpers de URLs ─────────────────────────

    @Nested
    inner class UrlHelpers {
        @Test
        fun `extractPublicId con version`() {
            assertThat(service.extractPublicId("https://res.cloudinary.com/c/raw/upload/v1700000000/harmos/r/a_1.pdf"))
                .isEqualTo("harmos/r/a_1.pdf")
        }

        @Test
        fun `extractPublicId sin version`() {
            assertThat(service.extractPublicId("https://res.cloudinary.com/c/image/upload/harmos/x/y.png"))
                .isEqualTo("harmos/x/y.png")
        }

        @Test
        fun `extractPublicId devuelve vacio para URL ajena`() {
            assertThat(service.extractPublicId("https://example.com/foo")).isEmpty()
        }

        @Test
        fun `extractFilenameFromPublicId saca el timestamp`() {
            assertThat(service.extractFilenameFromPublicId("harmos/reports/informe_1700000000000.pdf")).isEqualTo("informe.pdf")
        }

        @Test
        fun `extractFilenameFromPublicId sin timestamp devuelve el nombre`() {
            assertThat(service.extractFilenameFromPublicId("harmos/reports/informe.pdf")).isEqualTo("informe.pdf")
        }

        @Test
        fun `extractFilenameFromUrl combina ambos`() {
            assertThat(service.extractFilenameFromUrl("https://res.cloudinary.com/c/raw/upload/v1/harmos/r/plan_123.docx"))
                .isEqualTo("plan.docx")
        }

        @Test
        fun `getDownloadUrl detecta image raw y default`() {
            assertThat(service.getDownloadUrl("p/a_1.pdf", null, "https://res.cloudinary.com/c/image/upload/v1/p"))
                .isEqualTo("https://res.cloudinary.com/$cloudName/image/upload/fl_attachment/p/a_1.pdf?dl=a.pdf")
            assertThat(service.getDownloadUrl("p/a.pdf", "Custom.pdf", "https://res.cloudinary.com/c/raw/upload/v1/p"))
                .isEqualTo("https://res.cloudinary.com/$cloudName/raw/upload/fl_attachment/p/a.pdf?dl=Custom.pdf")
            assertThat(service.getDownloadUrl("p/a.pdf")).contains("/raw/upload/")
        }

        @Test
        fun `getDirectUrl usa el resource type de la URL original`() {
            assertThat(service.getDirectUrl("harmos/x", "https://res.cloudinary.com/c/image/upload/v1/harmos/x"))
                .contains("/image/upload/").contains("harmos/x")
            assertThat(service.getDirectUrl("harmos/x", "https://res.cloudinary.com/c/raw/upload/v1/harmos/x"))
                .contains("/raw/upload/")
            assertThat(service.getDirectUrl("harmos/x")).contains("/raw/upload/").startsWith("https://")
        }

        @Test
        fun `getTransformedImageUrl sin dimensiones devuelve la URL base`() {
            val url = service.getTransformedImageUrl("harmos/x")
            assertThat(url).contains(cloudName).doesNotContain("q_auto")
        }

        @Test
        fun `getTransformedImageUrl con ancho y alto arma la transformacion`() {
            assertThat(service.getTransformedImageUrl("harmos/x", 100, 50, "fit"))
                .isEqualTo("https://res.cloudinary.com/$cloudName/image/upload/q_auto,f_auto,c_fit,w_100,h_50/harmos/x")
            assertThat(service.getTransformedImageUrl("harmos/x", width = 100)).endsWith("c_fill,w_100/harmos/x")
            assertThat(service.getTransformedImageUrl("harmos/x", height = 70)).endsWith("c_fill,h_70/harmos/x")
        }

        @Test
        fun `getImageVariants devuelve los cinco tamanos`() {
            val variants = service.getImageVariants("harmos/x")
            assertThat(variants.keys).containsExactlyInAnyOrder("thumbnail", "small", "medium", "large", "original")
            assertThat(variants["thumbnail"]).contains("w_150,h_150")
            assertThat(variants["large"]).contains("w_1200,h_900")
        }

        @Test
        fun `getSignedUrl y getSignedDownloadUrl generan URLs firmadas`() {
            val signed = service.getSignedUrl("harmos/x")
            assertThat(signed).startsWith("https://").contains("/raw/upload/").contains("/s--")
            assertThat(service.getSignedDownloadUrl("harmos/x", "f.pdf", "image"))
                .contains("/image/upload/").endsWith("?fl_attachment=f.pdf")
        }

        @Test
        fun `getDocumentPreviewUrl y thumbnail usan la pagina pedida`() {
            assertThat(service.getDocumentPreviewUrl("p", "https://res.cloudinary.com/c/image/upload/v1/p", 3))
                .isEqualTo("https://res.cloudinary.com/$cloudName/image/upload/f_jpg,pg_3,w_800,h_600,c_fit/p")
            assertThat(service.getDocumentThumbnail("p", "https://res.cloudinary.com/c/raw/upload/v1/p", 2))
                .isEqualTo("https://res.cloudinary.com/$cloudName/raw/upload/f_jpg,pg_2,w_200,h_150,c_fit/p")
            assertThat(service.getDocumentPreviewUrl("p")).contains("/raw/upload/f_jpg,pg_1")
            assertThat(service.getDocumentThumbnail("p", "https://res.cloudinary.com/c/image/upload/p")).contains("/image/upload/")
        }

        @Test
        fun `getDocumentPages devuelve una entrada por pagina`() {
            val pages = service.getDocumentPages("p", null, 3)
            assertThat(pages).hasSize(3)
            assertThat(pages.map { it["page"] }).containsExactly(1, 2, 3)
            assertThat(pages[1]["preview_url"] as String).contains("pg_2")
            assertThat(pages[2]["thumbnail_url"] as String).contains("pg_3,w_200")
        }

        @Test
        fun `getDocumentType mapea extensiones`() {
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
