package ar.edu.itba.harmos.app.controller

import ar.edu.itba.harmos.dtos.requests.EditAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.CreateAnnouncementRequest
import ar.edu.itba.harmos.exceptions.GlobalExceptionHandler
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.security.resolvers.CurrentUserArgumentResolver
import ar.edu.itba.harmos.services.AnnouncementService
import ar.edu.itba.harmos.services.AppUserService
import ar.edu.itba.harmos.services.CloudinaryService
import ar.edu.itba.harmos.testutil.Fixtures
import ar.edu.itba.harmos.testutil.mAny
import ar.edu.itba.harmos.testutil.bootLikeJsonConverter
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.domain.PageImpl
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.hasSize

class AnnouncementControllerTest {
    private lateinit var announcementService: AnnouncementService
    private lateinit var cloudinaryService: CloudinaryService
    private lateinit var appUserService: AppUserService
    private lateinit var mockMvc: MockMvc

    private val author = Fixtures.doctor(10)
    private val otherDoctor = Fixtures.doctor(11)
    private val admin = Fixtures.admin(1)

    @BeforeEach
    fun setUp() {
        announcementService = mock(AnnouncementService::class.java)
        cloudinaryService = mock(CloudinaryService::class.java)
        appUserService = mock(AppUserService::class.java)
        listOf(author, otherDoctor, admin).forEach { `when`(appUserService.getAppUserById(it.id)).thenReturn(it) }
        mockMvc = MockMvcBuilders.standaloneSetup(AnnouncementController(announcementService, cloudinaryService))
            .setCustomArgumentResolvers(CurrentUserArgumentResolver(appUserService))
            .setControllerAdvice(GlobalExceptionHandler())
            .setMessageConverters(bootLikeJsonConverter())
            .build()
    }

    @AfterEach
    fun clear() = SecurityContextHolder.clearContext()

    private fun announcement(images: MutableList<String> = mutableListOf(), files: MutableList<String> = mutableListOf()): Announcement {
        val a = Fixtures.announcement(5, author, images = images, files = files)
        `when`(announcementService.getAnnouncementById(5L)).thenReturn(a)
        return a
    }

    private val createJson = """{"title":"Reunión","content":"Mañana 10hs","specialties":["Kinesiología"]}"""

    @Nested
    inner class Create {
        @Test
        fun `returns 401 without an authenticated user`() {
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isUnauthorized)
        }

        @Test
        fun `returns 400 when the title is missing`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content("""{"title":"","content":"x","specialties":[]}"""))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.title").exists())
        }

        @Test
        fun `returns 201 with the created announcement`() {
            Fixtures.authenticateAs(admin)
            `when`(announcementService.createAnnouncement(mAny(), mAny())).thenReturn(Fixtures.announcement(7, admin))

            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.createdByUserId").value(admin.id))
                .andExpect(jsonPath("$.createdByName").value(admin.name))
        }

        @Test
        fun `creates the announcement for every specialty when specialties is missing`() {
            Fixtures.authenticateAs(admin)
            `when`(announcementService.createAnnouncement(CreateAnnouncementRequest("Reunión", "Mañana 10hs"), admin))
                .thenReturn(Fixtures.announcement(7, admin))

            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content("""{"title":"Reunión","content":"Mañana 10hs"}"""))
                .andExpect(status().isCreated)
        }

        @Test
        fun `returns 400 naming a required field that is not sent`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content("""{"content":"x"}"""))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.title").value("Este campo es obligatorio."))
        }

        @Test
        fun `returns 400 naming a field with the wrong type`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content("""{"title":"a","content":"b","specialties":"Kine"}"""))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.specialties").value("Valor inválido."))
        }

        @Test
        fun `returns 400 when the body is not valid JSON`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.error").value("Los datos enviados no son válidos."))
        }

        @Test
        fun `returns 400 when the service returns null`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isBadRequest)
        }

        @Test
        fun `returns 500 when the service throws`() {
            Fixtures.authenticateAs(admin)
            `when`(announcementService.createAnnouncement(mAny(), mAny())).thenThrow(RuntimeException("db"))

            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isInternalServerError)
                .andExpect(jsonPath("$.error").value("Error interno"))
        }
    }

    @Nested
    inner class Read {
        @BeforeEach
        fun authenticate() {
            Fixtures.authenticateAs(admin)
            `when`(announcementService.canView(mAny(), mAny())).thenReturn(true)
        }

        @Test
        fun `findAll paginates and forwards the specialties filter with the current user`() {
            `when`(announcementService.searchAnnouncementsVisibleTo(admin, 0, 10, listOf("Kine", "Fono")))
                .thenReturn(PageImpl(listOf(Fixtures.announcement(1), Fixtures.announcement(2))))

            mockMvc.perform(get("/announcements").param("specialties", "Kine", "Fono"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.content", hasSize<Any>(2)))
        }

        @Test
        fun `findAll uses only the announcements visible to the current doctor`() {
            Fixtures.authenticateAs(otherDoctor)
            `when`(announcementService.searchAnnouncementsVisibleTo(otherDoctor, 0, 10, null))
                .thenReturn(PageImpl(listOf(Fixtures.announcement(3))))

            mockMvc.perform(get("/announcements"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.content", hasSize<Any>(1)))
                .andExpect(jsonPath("$.content[0].id").value(3))
        }

        @Test
        fun `read endpoints return 401 without an authenticated user`() {
            SecurityContextHolder.clearContext()
            announcement()

            mockMvc.perform(get("/announcements")).andExpect(status().isUnauthorized)
            mockMvc.perform(get("/announcements/5")).andExpect(status().isUnauthorized)
            mockMvc.perform(get("/announcements/5/files")).andExpect(status().isUnauthorized)
        }

        @Test
        fun `getById and getAnnouncementFiles return 404 when the user cannot view the announcement`() {
            Fixtures.authenticateAs(otherDoctor)
            val a = announcement()
            `when`(announcementService.canView(otherDoctor, a)).thenReturn(false)

            mockMvc.perform(get("/announcements/5")).andExpect(status().isNotFound)
            mockMvc.perform(get("/announcements/5/files"))
                .andExpect(status().isNotFound)
                .andExpect(jsonPath("$.error").value("Anuncio no encontrado"))
        }

        @Test
        fun `getById returns 200 and 404`() {
            announcement()
            mockMvc.perform(get("/announcements/5")).andExpect(status().isOk).andExpect(jsonPath("$.title").value("Título"))
            mockMvc.perform(get("/announcements/6")).andExpect(status().isNotFound)
        }

        @Test
        fun `getAnnouncementFiles returns 404 when missing`() {
            mockMvc.perform(get("/announcements/6/files"))
                .andExpect(status().isNotFound)
                .andExpect(jsonPath("$.error").value("Anuncio no encontrado"))
        }

        @Test
        fun `getAnnouncementFiles returns signed image URLs and expiring file URLs, never the stored ones`() {
            val image = "https://res.cloudinary.com/c/image/authenticated/s--a--/v1/harmos/announcements/foto.png"
            val pdf = "https://res.cloudinary.com/c/raw/authenticated/s--b--/v1/harmos/announcements/plan_1.pdf"
            announcement(images = mutableListOf(image), files = mutableListOf(pdf))
            `when`(cloudinaryService.signedDeliveryUrl(image)).thenReturn("signed-image")
            `when`(cloudinaryService.extractPublicId(image)).thenReturn("harmos/announcements/foto")
            `when`(cloudinaryService.extractPublicId(pdf)).thenReturn("harmos/announcements/plan_1.pdf")
            `when`(cloudinaryService.extractFilenameFromUrl(pdf)).thenReturn("plan.pdf")
            `when`(cloudinaryService.getDocumentType("plan.pdf")).thenReturn("pdf")
            `when`(cloudinaryService.resourceTypeOf(pdf)).thenReturn("raw")
            `when`(cloudinaryService.expiringUrl(pdf, false)).thenReturn("expiring-inline")
            `when`(cloudinaryService.expiringUrl(pdf, true)).thenReturn("expiring-attachment")

            mockMvc.perform(get("/announcements/5/files"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.images", hasSize<Any>(1)))
                .andExpect(jsonPath("$.images[0].url").value("signed-image"))
                .andExpect(jsonPath("$.images[0].public_id").value("harmos/announcements/foto"))
                .andExpect(jsonPath("$.files[0].url").value("expiring-inline"))
                .andExpect(jsonPath("$.files[0].direct_url").value("expiring-inline"))
                .andExpect(jsonPath("$.files[0].download_url").value("expiring-attachment"))
                .andExpect(jsonPath("$.files[0].filename").value("plan.pdf"))
                .andExpect(jsonPath("$.files[0].document_type").value("pdf"))
                .andExpect(jsonPath("$.files[0].resource_type").value("raw"))
                .andExpect(jsonPath("$.files[0].preview_url").doesNotExist())
                .andExpect(jsonPath("$.files[0].signed_url").doesNotExist())
        }

        @Test
        fun `getById maps images to signed URLs and files to expiring URLs`() {
            announcement(images = mutableListOf("stored-image"), files = mutableListOf("stored-file"))
            `when`(cloudinaryService.signedDeliveryUrl("stored-image")).thenReturn("signed-image")
            `when`(cloudinaryService.expiringUrl("stored-file", false)).thenReturn("expiring-file")
            `when`(cloudinaryService.expiringUrl("stored-file", true)).thenReturn("expiring-download")
            `when`(cloudinaryService.extractFilenameFromUrl("stored-file")).thenReturn("plan.pdf")

            mockMvc.perform(get("/announcements/5"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.images[0]").value("signed-image"))
                .andExpect(jsonPath("$.files[0].url").value("expiring-file"))
                .andExpect(jsonPath("$.files[0].download_url").value("expiring-download"))
                .andExpect(jsonPath("$.files[0].filename").value("plan.pdf"))
        }

        @Test
        fun `getAnnouncementFiles returns 500 when Cloudinary fails`() {
            announcement(images = mutableListOf("img"))
            `when`(cloudinaryService.extractPublicId("img")).thenThrow(RuntimeException("cloudinary"))

            mockMvc.perform(get("/announcements/5/files"))
                .andExpect(status().isInternalServerError)
                .andExpect(jsonPath("$.error", containsString("cloudinary")))
        }
    }

    @Nested
    inner class Ownership {
        private val editJson = """{"title":"Nuevo título","content":null}"""

        @Test
        fun `update returns 401 without a user and 404 when missing`() {
            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(author)
            mockMvc.perform(put("/announcements/6").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isNotFound)
        }

        @Test
        fun `update returns 403 when another doctor tries to edit`() {
            announcement()
            Fixtures.authenticateAs(otherDoctor)

            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isForbidden)
                .andExpect(jsonPath("$.error").value("Solo quien creó el anuncio o un administrador puede editarlo"))
            verify(announcementService, never()).updateAnnouncement(org.mockito.Mockito.anyLong(), mAny())
        }

        @Test
        fun `update returns 200 for the author and for an admin`() {
            val a = announcement()
            `when`(announcementService.updateAnnouncement(org.mockito.Mockito.eq(5L), mAny<EditAnnouncementRequest>())).thenReturn(a)

            Fixtures.authenticateAs(author)
            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isOk)
            Fixtures.authenticateAs(admin)
            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isOk)
        }

        @Test
        fun `update returns 404 when it disappears between the check and the edit`() {
            announcement()
            `when`(announcementService.updateAnnouncement(org.mockito.Mockito.eq(5L), mAny<EditAnnouncementRequest>()))
                .thenThrow(RuntimeException("Announcement not found"))
            Fixtures.authenticateAs(author)

            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isNotFound)
        }

        @Test
        fun `update returns 400 when the title exceeds 255 characters`() {
            announcement()
            Fixtures.authenticateAs(author)
            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content("""{"title":"${"x".repeat(256)}"}"""))
                .andExpect(status().isBadRequest)
        }

        @Test
        fun `delete returns 401, 404, 403 and 204`() {
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isUnauthorized)

            Fixtures.authenticateAs(author)
            mockMvc.perform(delete("/announcements/6")).andExpect(status().isNotFound)
                .andExpect(jsonPath("$.error").value("Anuncio no encontrado"))

            announcement()
            Fixtures.authenticateAs(otherDoctor)
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isForbidden)
                .andExpect(jsonPath("$.error").value("Solo quien creó el anuncio o un administrador puede eliminarlo"))
            verify(announcementService, never()).deleteAnnouncement(5L)

            `when`(announcementService.deleteAnnouncement(5L)).thenReturn(true)
            Fixtures.authenticateAs(author)
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isNoContent)
        }

        @Test
        fun `delete returns 404 when the service could not delete`() {
            announcement()
            Fixtures.authenticateAs(admin)
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isNotFound)
        }
    }

    @Nested
    inner class Files {
        private fun png(name: String = "foto.png", size: Int = 2048) = MockMultipartFile("images", name, "image/png", ByteArray(size) { 1 })
        private fun pdf(name: String = "plan.pdf", size: Int = 2048) = MockMultipartFile("files", name, "application/pdf", ByteArray(size) { 1 })

        @Test
        fun `upload returns 401 and 404`() {
            mockMvc.perform(multipart("/announcements/5/files").file(png())).andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(admin)
            mockMvc.perform(multipart("/announcements/6/files").file(png())).andExpect(status().isNotFound)
        }

        @Test
        fun `upload stores images and files and adds them to the announcement`() {
            val a = announcement()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.uploadImage(mAny(), anyString())).thenReturn("https://cdn/img.png")
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("https://cdn/plan.pdf")
            `when`(cloudinaryService.signedDeliveryUrl("https://cdn/img.png")).thenReturn("signed-image")
            `when`(cloudinaryService.expiringUrl("https://cdn/plan.pdf", true)).thenReturn("expiring-attachment")

            mockMvc.perform(multipart("/announcements/5/files").file(png()).file(pdf()))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.uploaded").value(2))
                .andExpect(jsonPath("$.images[0].url").value("signed-image"))
                .andExpect(jsonPath("$.files[0].filename").value("plan.pdf"))
                .andExpect(jsonPath("$.files[0].download_url").value("expiring-attachment"))
                .andExpect(jsonPath("$.errors").doesNotExist())

            org.assertj.core.api.Assertions.assertThat(a.images).containsExactly("https://cdn/img.png")
            org.assertj.core.api.Assertions.assertThat(a.files).containsExactly("https://cdn/plan.pdf")
            verify(announcementService).updateAnnouncementFiles(a)
        }

        @Test
        fun `upload collects per-file errors without stopping the rest`() {
            announcement()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.uploadImage(mAny(), anyString()))
                .thenThrow(IllegalArgumentException("formato"))
                .thenThrow(RuntimeException("timeout"))
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("https://cdn/ok.pdf")

            mockMvc.perform(
                multipart("/announcements/5/files")
                    .file(png(size = 0))
                    .file(png(name = "", size = 10))
                    .file(png(name = "grande.png", size = 10 * 1024 * 1024 + 1))
                    .file(png(name = "a.png"))
                    .file(png(name = "b.png"))
                    .file(pdf(size = 0))
                    .file(pdf(name = "", size = 10))
                    .file(pdf(name = "ok.pdf"))
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.uploaded").value(1))
                .andExpect(jsonPath("$.errors", hasSize<Any>(7)))
                .andExpect(jsonPath("$.errors[2]", containsString("máximo 10MB")))
                .andExpect(jsonPath("$.errors[3]", containsString("formato")))
                .andExpect(jsonPath("$.errors[4]", containsString("Error de Cloudinary")))
        }

        @Test
        fun `upload rejects files over 50MB and reports Cloudinary document errors`() {
            announcement()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.uploadDocument(mAny(), anyString()))
                .thenThrow(IllegalArgumentException("tipo"))
                .thenThrow(RuntimeException("caído"))

            mockMvc.perform(
                multipart("/announcements/5/files")
                    .file(pdf(name = "enorme.pdf", size = 50 * 1024 * 1024 + 1))
                    .file(pdf(name = "a.pdf"))
                    .file(pdf(name = "b.pdf"))
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.uploaded").value(0))
                .andExpect(jsonPath("$.errors[0]", containsString("máximo 50MB")))
                .andExpect(jsonPath("$.errors[1]", containsString("tipo")))
                .andExpect(jsonPath("$.errors[2]", containsString("caído")))
        }

        @Test
        fun `upload returns 500 when saving the announcement fails`() {
            announcement()
            Fixtures.authenticateAs(admin)
            `when`(announcementService.updateAnnouncementFiles(mAny())).thenThrow(RuntimeException("db"))

            mockMvc.perform(multipart("/announcements/5/files"))
                .andExpect(status().isInternalServerError)
        }

        private val storedImage = "https://res.cloudinary.com/c/image/authenticated/s--a--/v1/harmos/announcements/foto.png"
        private val storedPdf = "https://res.cloudinary.com/c/raw/authenticated/s--b--/v1/harmos/announcements/plan.pdf"

        private fun stubPublicIds() {
            `when`(cloudinaryService.extractPublicId(storedImage)).thenReturn("harmos/announcements/foto")
            `when`(cloudinaryService.extractPublicId(storedPdf)).thenReturn("harmos/announcements/plan.pdf")
        }

        private fun deleteFile(type: String, publicId: String = "harmos/announcements/foto") =
            mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(HttpMethod.DELETE, "/announcements/5/files")
                    .param("publicId", publicId).param("type", type)
            )

        @Test
        fun `deleteFile returns 401 and 404`() {
            deleteFile("image").andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(admin)
            deleteFile("image").andExpect(status().isNotFound).andExpect(jsonPath("$.error").value("Anuncio no encontrado"))
        }

        @Test
        fun `deleteFile removes the image from Cloudinary and the announcement`() {
            val a = announcement(images = mutableListOf(storedImage))
            stubPublicIds()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteByUrl(storedImage)).thenReturn(true)

            deleteFile("image").andExpect(status().isOk)

            org.assertj.core.api.Assertions.assertThat(a.images).isEmpty()
            verify(announcementService).updateAnnouncementFiles(a)
        }

        @Test
        fun `deleteFile removes a document by its public_id`() {
            val a = announcement(files = mutableListOf(storedPdf))
            stubPublicIds()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteByUrl(storedPdf)).thenReturn(true)

            deleteFile("file", "harmos/announcements/plan.pdf").andExpect(status().isOk)
            org.assertj.core.api.Assertions.assertThat(a.files).isEmpty()
        }

        @Test
        fun `deleteFile returns 404 without touching Cloudinary when the asset is not in the announcement`() {
            announcement(images = mutableListOf(storedImage))
            stubPublicIds()
            Fixtures.authenticateAs(admin)

            deleteFile("image", "harmos/otro/anuncio").andExpect(status().isNotFound)

            verify(cloudinaryService, never()).deleteByUrl(anyString())
            verify(announcementService, never()).updateAnnouncementFiles(mAny())
        }

        @Test
        fun `deleteFile returns 404 when Cloudinary could not delete it`() {
            announcement(images = mutableListOf(storedImage))
            stubPublicIds()
            Fixtures.authenticateAs(admin)

            deleteFile("image").andExpect(status().isNotFound)
            verify(announcementService, never()).updateAnnouncementFiles(mAny())
        }

        @Test
        fun `deleteFile with an invalid type returns 400 without touching Cloudinary`() {
            announcement(files = mutableListOf(storedPdf))
            stubPublicIds()
            Fixtures.authenticateAs(admin)

            deleteFile("video", "harmos/announcements/plan.pdf").andExpect(status().isBadRequest)

            verify(cloudinaryService, never()).deleteByUrl(anyString())
            verify(announcementService, never()).updateAnnouncementFiles(mAny())
        }

        @Test
        fun `deleteFile returns 500 when Cloudinary throws`() {
            announcement(images = mutableListOf(storedImage))
            stubPublicIds()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteByUrl(anyString())).thenThrow(RuntimeException("x"))

            deleteFile("image").andExpect(status().isInternalServerError)
        }
    }
}
