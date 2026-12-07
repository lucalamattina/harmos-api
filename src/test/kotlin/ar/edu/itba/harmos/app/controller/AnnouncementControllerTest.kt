package ar.edu.itba.harmos.app.controller

import ar.edu.itba.harmos.dtos.requests.EditAnnouncementRequest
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

    // ───────────────────────── create ─────────────────────────

    @Nested
    inner class Create {
        @Test
        fun `401 sin usuario`() {
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isUnauthorized)
        }

        @Test
        fun `400 si falta el titulo`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content("""{"title":"","content":"x","specialties":[]}"""))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.title").exists())
        }

        @Test
        fun `201 con el anuncio creado`() {
            Fixtures.authenticateAs(admin)
            `when`(announcementService.createAnnouncement(mAny(), mAny())).thenReturn(Fixtures.announcement(7, admin))

            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.createdByUserId").value(admin.id))
        }

        @Test
        fun `400 si el service devuelve null`() {
            Fixtures.authenticateAs(admin)
            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isBadRequest)
        }

        @Test
        fun `500 si el service explota`() {
            Fixtures.authenticateAs(admin)
            `when`(announcementService.createAnnouncement(mAny(), mAny())).thenThrow(RuntimeException("db"))

            mockMvc.perform(post("/announcements").contentType(MediaType.APPLICATION_JSON).content(createJson))
                .andExpect(status().isInternalServerError)
                .andExpect(jsonPath("$.error").value("Error interno"))
        }
    }

    // ───────────────────────── lectura ─────────────────────────

    @Nested
    inner class Read {
        @Test
        fun `findAll pagina y pasa el filtro de especialidades`() {
            `when`(announcementService.searchAnnouncementsByPage(0, 10, listOf("Kine", "Fono")))
                .thenReturn(PageImpl(listOf(Fixtures.announcement(1), Fixtures.announcement(2))))

            mockMvc.perform(get("/announcements").param("specialties", "Kine", "Fono"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.content", hasSize<Any>(2)))
        }

        @Test
        fun `getById 200 y 404`() {
            announcement()
            mockMvc.perform(get("/announcements/5")).andExpect(status().isOk).andExpect(jsonPath("$.title").value("Título"))
            mockMvc.perform(get("/announcements/6")).andExpect(status().isNotFound)
        }

        @Test
        fun `getAnnouncementFiles 404 si no existe`() {
            mockMvc.perform(get("/announcements/6/files"))
                .andExpect(status().isNotFound)
                .andExpect(jsonPath("$.error").value("Anuncio no encontrado"))
        }

        @Test
        fun `getAnnouncementFiles arma variantes y previews solo para documentos`() {
            announcement(
                images = mutableListOf("https://res.cloudinary.com/c/image/upload/v1/harmos/announcements/foto.png"),
                files = mutableListOf(
                    "https://res.cloudinary.com/c/raw/upload/v1/harmos/announcements/plan_1.pdf",
                    "https://res.cloudinary.com/c/raw/upload/v1/harmos/announcements/notas_2.zip"
                )
            )
            `when`(cloudinaryService.extractFilenameFromUrl(anyString())).thenAnswer {
                if ((it.arguments[0] as String).endsWith(".pdf")) "plan.pdf" else "notas.zip"
            }
            `when`(cloudinaryService.getDocumentType("plan.pdf")).thenReturn("pdf")
            `when`(cloudinaryService.getDocumentType("notas.zip")).thenReturn("document")
            `when`(cloudinaryService.extractPublicId(anyString())).thenReturn("pid")
            `when`(cloudinaryService.getDocumentPreviewUrl(anyString(), anyString(), org.mockito.Mockito.anyInt())).thenReturn("preview")

            mockMvc.perform(get("/announcements/5/files"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.images", hasSize<Any>(1)))
                .andExpect(jsonPath("$.files[0].document_type").value("pdf"))
                .andExpect(jsonPath("$.files[0].resource_type").value("raw"))
                .andExpect(jsonPath("$.files[0].preview_url").value("preview"))
                .andExpect(jsonPath("$.files[1].preview_url").doesNotExist())
        }

        @Test
        fun `getAnnouncementFiles 500 si Cloudinary falla`() {
            announcement(images = mutableListOf("img"))
            `when`(cloudinaryService.extractPublicId("img")).thenThrow(RuntimeException("cloudinary"))

            mockMvc.perform(get("/announcements/5/files"))
                .andExpect(status().isInternalServerError)
                .andExpect(jsonPath("$.error", containsString("cloudinary")))
        }
    }

    // ───────────────────────── update / delete: permisos ─────────────────────────

    @Nested
    inner class Ownership {
        private val editJson = """{"title":"Nuevo título","content":null}"""

        @Test
        fun `update 401 sin usuario y 404 si no existe`() {
            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(author)
            mockMvc.perform(put("/announcements/6").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isNotFound)
        }

        @Test
        fun `update 403 si otro doctor intenta editar`() {
            announcement()
            Fixtures.authenticateAs(otherDoctor)

            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isForbidden)
            verify(announcementService, never()).updateAnnouncement(org.mockito.Mockito.anyLong(), mAny())
        }

        @Test
        fun `update 200 para el autor y para el admin`() {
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
        fun `update 404 si desaparece entre el chequeo y la edicion`() {
            announcement()
            `when`(announcementService.updateAnnouncement(org.mockito.Mockito.eq(5L), mAny<EditAnnouncementRequest>()))
                .thenThrow(RuntimeException("Announcement not found"))
            Fixtures.authenticateAs(author)

            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content(editJson))
                .andExpect(status().isNotFound)
        }

        @Test
        fun `update 400 si el titulo supera 255`() {
            announcement()
            Fixtures.authenticateAs(author)
            mockMvc.perform(put("/announcements/5").contentType(MediaType.APPLICATION_JSON).content("""{"title":"${"x".repeat(256)}"}"""))
                .andExpect(status().isBadRequest)
        }

        @Test
        fun `delete 401 404 403 204`() {
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isUnauthorized)

            Fixtures.authenticateAs(author)
            mockMvc.perform(delete("/announcements/6")).andExpect(status().isNotFound)

            announcement()
            Fixtures.authenticateAs(otherDoctor)
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isForbidden)
            verify(announcementService, never()).deleteAnnouncement(5L)

            `when`(announcementService.deleteAnnouncement(5L)).thenReturn(true)
            Fixtures.authenticateAs(author)
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isNoContent)
        }

        @Test
        fun `delete 404 si el service no pudo borrar`() {
            announcement()
            Fixtures.authenticateAs(admin)
            mockMvc.perform(delete("/announcements/5")).andExpect(status().isNotFound)
        }
    }

    // ───────────────────────── archivos ─────────────────────────

    @Nested
    inner class Files {
        private fun png(name: String = "foto.png", size: Int = 2048) = MockMultipartFile("images", name, "image/png", ByteArray(size) { 1 })
        private fun pdf(name: String = "plan.pdf", size: Int = 2048) = MockMultipartFile("files", name, "application/pdf", ByteArray(size) { 1 })

        @Test
        fun `upload 401 y 404`() {
            mockMvc.perform(multipart("/announcements/5/files").file(png())).andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(admin)
            mockMvc.perform(multipart("/announcements/6/files").file(png())).andExpect(status().isNotFound)
        }

        @Test
        fun `upload sube imagenes y archivos y los agrega al anuncio`() {
            val a = announcement()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.uploadImage(mAny(), anyString())).thenReturn("https://cdn/img.png")
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("https://cdn/plan.pdf")

            mockMvc.perform(multipart("/announcements/5/files").file(png()).file(pdf()))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.uploaded").value(2))
                .andExpect(jsonPath("$.files[0].filename").value("plan.pdf"))
                .andExpect(jsonPath("$.errors").doesNotExist())

            org.assertj.core.api.Assertions.assertThat(a.images).containsExactly("https://cdn/img.png")
            org.assertj.core.api.Assertions.assertThat(a.files).containsExactly("https://cdn/plan.pdf")
            verify(announcementService).updateAnnouncementFiles(a)
        }

        @Test
        fun `upload junta errores por archivo sin cortar el resto`() {
            announcement()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.uploadImage(mAny(), anyString()))
                .thenThrow(IllegalArgumentException("formato"))
                .thenThrow(RuntimeException("timeout"))
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("https://cdn/ok.pdf")

            mockMvc.perform(
                multipart("/announcements/5/files")
                    .file(png(size = 0))                       // vacío
                    .file(png(name = "", size = 10))           // sin nombre
                    .file(png(name = "grande.png", size = 10 * 1024 * 1024 + 1))
                    .file(png(name = "a.png"))                 // IllegalArgumentException
                    .file(png(name = "b.png"))                 // RuntimeException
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
        fun `upload archivo de mas de 50MB y error de Cloudinary en documento`() {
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
        fun `upload 500 si falla guardar el anuncio`() {
            announcement()
            Fixtures.authenticateAs(admin)
            `when`(announcementService.updateAnnouncementFiles(mAny())).thenThrow(RuntimeException("db"))

            mockMvc.perform(multipart("/announcements/5/files"))
                .andExpect(status().isInternalServerError)
        }

        private fun deleteFile(type: String, url: String = "https://cdn/img.png") =
            mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(HttpMethod.DELETE, "/announcements/5/files")
                    .param("fileUrl", url).param("type", type)
            )

        @Test
        fun `deleteFile 401 y 404`() {
            deleteFile("image").andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(admin)
            deleteFile("image").andExpect(status().isNotFound).andExpect(jsonPath("$.error").value("Anuncio no encontrado"))
        }

        @Test
        fun `deleteFile quita la imagen de Cloudinary y del anuncio`() {
            val a = announcement(images = mutableListOf("https://cdn/img.png"))
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteFileEnhanced("https://cdn/img.png", "image")).thenReturn(true)

            deleteFile("image").andExpect(status().isOk)

            org.assertj.core.api.Assertions.assertThat(a.images).isEmpty()
            verify(announcementService).updateAnnouncementFiles(a)
        }

        @Test
        fun `deleteFile quita un documento como raw`() {
            val a = announcement(files = mutableListOf("https://cdn/plan.pdf"))
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteFileEnhanced("https://cdn/plan.pdf", "raw")).thenReturn(true)

            deleteFile("file", "https://cdn/plan.pdf").andExpect(status().isOk)
            org.assertj.core.api.Assertions.assertThat(a.files).isEmpty()
        }

        @Test
        fun `deleteFile 404 si Cloudinary no lo pudo borrar`() {
            announcement(images = mutableListOf("https://cdn/img.png"))
            Fixtures.authenticateAs(admin)

            deleteFile("image").andExpect(status().isNotFound)
            verify(announcementService, never()).updateAnnouncementFiles(mAny())
        }

        /**
         * BUG documentado: con un type inválido el controller ya borró el archivo de
         * Cloudinary (como "raw") antes de validar el tipo y responder 400. El archivo
         * queda referenciado en el anuncio pero ya no existe.
         */
        @Test
        fun `deleteFile con tipo invalido borra en Cloudinary antes de responder 400 (bug conocido)`() {
            announcement(files = mutableListOf("https://cdn/plan.pdf"))
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteFileEnhanced("https://cdn/plan.pdf", "raw")).thenReturn(true)

            deleteFile("video", "https://cdn/plan.pdf").andExpect(status().isBadRequest)

            verify(cloudinaryService).deleteFileEnhanced("https://cdn/plan.pdf", "raw")
            verify(announcementService, never()).updateAnnouncementFiles(mAny())
        }

        @Test
        fun `deleteFile 500 si Cloudinary lanza`() {
            announcement()
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenThrow(RuntimeException("x"))

            deleteFile("image").andExpect(status().isInternalServerError)
        }
    }
}
