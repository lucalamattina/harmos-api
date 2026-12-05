package ar.edu.itba.harmos.app.config.demo

import ar.edu.itba.harmos.services.CloudinaryService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mockingDetails
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.web.multipart.MultipartFile

@ExtendWith(MockitoExtension::class)
class DemoAssetUploaderTest {

    @Mock private lateinit var cloudinaryService: CloudinaryService

    private lateinit var uploader: DemoAssetUploader

    private val pdf = "demo/informes/informe-psicologia-luna.pdf"
    private val png = "demo/anuncios/horario-enero.png"

    @BeforeEach
    fun setUp() {
        uploader = DemoAssetUploader(cloudinaryService)
    }

    // Mockito's any() returns null; a generic return type keeps Kotlin from null-checking it at the call site.
    private fun <T> anyOf(type: Class<T>): T = any(type)

    private fun uploadedFile(method: String): MultipartFile =
        mockingDetails(cloudinaryService).invocations.single { it.method.name == method }.arguments[0] as MultipartFile

    @Test
    fun `uploadDocument passes original filename and pdf content type`() {
        doReturn("https://res.test/doc.pdf").`when`(cloudinaryService).uploadDocument(anyOf(MultipartFile::class.java), anyString())

        val url = uploader.uploadDocument(pdf, "reports")

        assertThat(url).isEqualTo("https://res.test/doc.pdf")
        val file = uploadedFile("uploadDocument")
        assertThat(file.originalFilename).isEqualTo("informe-psicologia-luna.pdf")
        assertThat(file.contentType).isEqualTo("application/pdf")
        assertThat(file.bytes).isEqualTo(javaClass.classLoader.getResourceAsStream(pdf)!!.readBytes())
        assertThat(mockingDetails(cloudinaryService).invocations.single().arguments[1]).isEqualTo("reports")
    }

    @Test
    fun `uploadImage passes png content type`() {
        doReturn("https://res.test/img.png").`when`(cloudinaryService).uploadImage(anyOf(MultipartFile::class.java), anyString())

        assertThat(uploader.uploadImage(png, "announcements")).isEqualTo("https://res.test/img.png")
        assertThat(uploadedFile("uploadImage").contentType).isEqualTo("image/png")
    }

    @Test
    fun `returns null when the resource does not exist`() {
        assertThat(uploader.uploadDocument("demo/no-existe.pdf", "reports")).isNull()
        assertThat(mockingDetails(cloudinaryService).invocations).isEmpty()
    }

    @Test
    fun `returns null and does not throw when cloudinary fails`() {
        doThrow(RuntimeException("cloudinary caído")).`when`(cloudinaryService).uploadDocument(anyOf(MultipartFile::class.java), anyString())

        assertThat(uploader.uploadDocument(pdf, "reports")).isNull()
    }
}
