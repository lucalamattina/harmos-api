package ar.edu.itba.harmos.app.controller

import ar.edu.itba.harmos.dtos.requests.EditReportRequest
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.security.resolvers.CurrentUserArgumentResolver
import ar.edu.itba.harmos.services.AppUserService
import ar.edu.itba.harmos.services.CloudinaryAsset
import ar.edu.itba.harmos.services.CloudinaryService
import ar.edu.itba.harmos.services.ReportService
import ar.edu.itba.harmos.testutil.Fixtures
import ar.edu.itba.harmos.testutil.mAny
import ar.edu.itba.harmos.testutil.captor
import ar.edu.itba.harmos.testutil.captureK
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.ArgumentMatchers.nullable
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.anyLong
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.multipart.MultipartFile

class ReportControllerCrudTest {
    private lateinit var reportService: ReportService
    private lateinit var cloudinaryService: CloudinaryService
    private lateinit var appUserService: AppUserService
    private lateinit var mockMvc: MockMvc

    private val kine = Fixtures.specialty(1)
    private val author = Fixtures.doctor(10, specialty = kine)
    private val colleague = Fixtures.doctor(11)
    private val outsider = Fixtures.doctor(12)
    private val admin = Fixtures.admin(1)
    private val patient = Fixtures.patient(100, mutableListOf(author, colleague))
    private val report = Fixtures.report(50, author, patient, kine)

    @BeforeEach
    fun setUp() {
        reportService = mock(ReportService::class.java)
        cloudinaryService = mock(CloudinaryService::class.java)
        appUserService = mock(AppUserService::class.java)
        listOf(author, colleague, outsider, admin).forEach { `when`(appUserService.getAppUserById(it.id)).thenReturn(it) }
        `when`(reportService.isAdmin(mAny())).thenAnswer { (it.arguments[0] as AppUser).id == admin.id }
        `when`(reportService.getReportById(50L)).thenReturn(report)
        `when`(cloudinaryService.extractPublicId(anyString())).thenReturn("harmos/reports/informe_123.pdf")
        `when`(cloudinaryService.extractFilenameFromUrl(anyString())).thenReturn("informe.pdf")
        `when`(cloudinaryService.expiringUrl(anyString(), org.mockito.Mockito.anyBoolean())).thenAnswer {
            if (it.arguments[1] as Boolean) "https://dl" else "https://view"
        }
        mockMvc = MockMvcBuilders.standaloneSetup(ReportController(reportService, cloudinaryService))
            .setCustomArgumentResolvers(CurrentUserArgumentResolver(appUserService))
            .build()
    }

    @AfterEach
    fun clear() = SecurityContextHolder.clearContext()

    private fun putMultipart(id: Long) = multipart(org.springframework.http.HttpMethod.PUT, "/reports/$id")

    private fun pdf(name: String = "nuevo.pdf", size: Int = 2048, type: String = "application/pdf") =
        MockMultipartFile("file", name, type, ByteArray(size) { 1 })

    @Nested
    inner class GetById {
        @Test
        fun `returns 401 without an authenticated user`() {
            mockMvc.perform(get("/reports/50")).andExpect(status().isUnauthorized)
        }

        @Test
        fun `returns 400 for a non-positive id`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(get("/reports/0")).andExpect(status().isBadRequest)
        }

        @Test
        fun `returns 404 when it does not exist`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(get("/reports/51")).andExpect(status().isNotFound)
        }

        @Test
        fun `returns 403 for a doctor unrelated to the patient`() {
            Fixtures.authenticateAs(outsider)
            mockMvc.perform(get("/reports/50"))
                .andExpect(status().isForbidden)
                .andExpect(jsonPath("$.error").value("No tienes acceso a este reporte"))
        }

        @Test
        fun `returns 200 for the author, the patient's other doctors and an admin`() {
            for (u in listOf(author, colleague, admin)) {
                Fixtures.authenticateAs(u)
                mockMvc.perform(get("/reports/50"))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.id").value(50))
                    .andExpect(jsonPath("$.patient.id").value(100))
            }
        }

        @Test
        fun `returns 500 when the service fails`() {
            `when`(reportService.getReportById(52L)).thenThrow(RuntimeException("db"))
            Fixtures.authenticateAs(author)
            mockMvc.perform(get("/reports/52")).andExpect(status().isInternalServerError)
        }
    }

    @Nested
    inner class Update {
        @Test
        fun `returns 401 without a user and 400 for an invalid id`() {
            mockMvc.perform(putMultipart(50).param("title", "x")).andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(author)
            mockMvc.perform(putMultipart(-1).param("title", "x")).andExpect(status().isBadRequest)
        }

        @Test
        fun `returns 404 when it does not exist`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(putMultipart(51).param("title", "x")).andExpect(status().isNotFound)
        }

        @Test
        fun `returns 403 when the user is not the author even if assigned to the patient`() {
            Fixtures.authenticateAs(colleague)
            mockMvc.perform(putMultipart(50).param("title", "x"))
                .andExpect(status().isForbidden)
                .andExpect(jsonPath("$.error", containsString("Solo el doctor que creó el reporte")))
            verify(reportService, never()).updateReport(anyLong(), mAny(), mAny(), nullable(MultipartFile::class.java))
        }

        @Test
        fun `returns 400 with field-keyed errors`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(
                putMultipart(50).file(pdf(name = "virus.exe", type = "application/octet-stream"))
                    .param("title", " ").param("patientId", "0").param("specialtyId", "-3")
            )
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.patientId").exists())
                .andExpect(jsonPath("$.errors.specialtyId").exists())
                .andExpect(jsonPath("$.errors.file", containsString("no permitido")))
        }

        @Test
        fun `returns 400 when the title exceeds 255 characters`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(putMultipart(50).param("title", "x".repeat(256)))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.title", containsString("255")))
        }

        @Test
        fun `returns 400 when no field is sent`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(putMultipart(50))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.error", containsString("al menos un campo")))
        }

        @Test
        fun `returns 200 for the author and trims the title`() {
            Fixtures.authenticateAs(author)
            `when`(reportService.updateReport(anyLong(), mAny(), mAny(), nullable(MultipartFile::class.java))).thenReturn(report)

            mockMvc.perform(putMultipart(50).param("title", "  Nuevo  "))
                .andExpect(status().isOk)

            val req = captor<EditReportRequest>()
            verify(reportService).updateReport(org.mockito.Mockito.eq(50L), req.captureK(), mAny(), nullable(MultipartFile::class.java))
            org.assertj.core.api.Assertions.assertThat(req.value).isEqualTo(EditReportRequest(title = "Nuevo"))
        }

        @Test
        fun `returns 200 for an admin who is not the author, with a new file`() {
            Fixtures.authenticateAs(admin)
            `when`(reportService.updateReport(anyLong(), mAny(), mAny(), nullable(MultipartFile::class.java))).thenReturn(report)

            mockMvc.perform(putMultipart(50).file(pdf())).andExpect(status().isOk)
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource(
            "illegalArgument,400",
            "illegalAccess,403",
            "runtime,500",
            "nullResult,500"
        )
        fun `maps service errors to status codes`(kind: String, expected: Int) {
            Fixtures.authenticateAs(author)
            val stub = `when`(reportService.updateReport(anyLong(), mAny(), mAny(), nullable(MultipartFile::class.java)))
            when (kind) {
                "illegalArgument" -> stub.thenThrow(IllegalArgumentException("Paciente no encontrado"))
                "illegalAccess" -> stub.thenAnswer { throw IllegalAccessException("sin acceso") }
                "runtime" -> stub.thenThrow(RuntimeException("cloudinary"))
                else -> stub.thenReturn(null)
            }

            mockMvc.perform(putMultipart(50).param("patientId", "100"))
                .andExpect(status().`is`(expected))
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `returns 401, 400 and 404`() {
            mockMvc.perform(delete("/reports/50")).andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(author)
            mockMvc.perform(delete("/reports/0")).andExpect(status().isBadRequest)
            mockMvc.perform(delete("/reports/51")).andExpect(status().isNotFound)
        }

        @Test
        fun `returns 403 when the user is not the author`() {
            Fixtures.authenticateAs(colleague)
            mockMvc.perform(delete("/reports/50")).andExpect(status().isForbidden)
            verify(reportService, never()).deleteReport(anyLong(), mAny())
        }

        @Test
        fun `returns 200 when deleted and 500 when the service could not delete`() {
            Fixtures.authenticateAs(author)
            `when`(reportService.deleteReport(org.mockito.Mockito.eq(50L), mAny())).thenReturn(true)
            mockMvc.perform(delete("/reports/50")).andExpect(status().isOk)

            Fixtures.authenticateAs(admin)
            `when`(reportService.deleteReport(org.mockito.Mockito.eq(50L), mAny())).thenReturn(false)
            mockMvc.perform(delete("/reports/50")).andExpect(status().isInternalServerError)
        }

        @Test
        fun `returns 500 when the service throws`() {
            Fixtures.authenticateAs(author)
            `when`(reportService.deleteReport(org.mockito.Mockito.eq(50L), mAny())).thenThrow(RuntimeException("db"))
            mockMvc.perform(delete("/reports/50")).andExpect(status().isInternalServerError)
        }
    }

    @Nested
    inner class File {
        @Test
        fun `returns 401, 400, 404 and 403`() {
            mockMvc.perform(get("/reports/50/file")).andExpect(status().isUnauthorized)
            Fixtures.authenticateAs(outsider)
            mockMvc.perform(get("/reports/0/file")).andExpect(status().isBadRequest)
            mockMvc.perform(get("/reports/51/file")).andExpect(status().isNotFound)
            mockMvc.perform(get("/reports/50/file")).andExpect(status().isForbidden)
        }

        @Test
        fun `does not generate any URL when access is forbidden`() {
            Fixtures.authenticateAs(outsider)

            mockMvc.perform(get("/reports/50/file")).andExpect(status().isForbidden)

            verify(cloudinaryService, never()).expiringUrl(anyString(), org.mockito.Mockito.anyBoolean())
            verify(cloudinaryService, never()).signedDeliveryUrl(anyString())
        }

        @Test
        fun `returns 404 when the report has no file`() {
            `when`(reportService.getReportById(53L)).thenReturn(Fixtures.report(53, author, patient, fileUrl = ""))
            Fixtures.authenticateAs(author)
            mockMvc.perform(get("/reports/53/file"))
                .andExpect(status().isNotFound)
                .andExpect(jsonPath("$.error", containsString("no tiene archivo")))
        }

        @Test
        fun `returns 500 when the stored URL is not a Cloudinary asset`() {
            Fixtures.authenticateAs(author)
            `when`(cloudinaryService.assetFromUrl(anyString())).thenReturn(null)
            mockMvc.perform(get("/reports/50/file")).andExpect(status().isInternalServerError)
            verify(cloudinaryService, never()).expiringUrl(anyString(), org.mockito.Mockito.anyBoolean())
        }

        @Test
        fun `returns 200 with file info for a colleague doctor`() {
            Fixtures.authenticateAs(colleague)
            `when`(cloudinaryService.assetFromUrl(report.fileUrl))
                .thenReturn(CloudinaryAsset("harmos/reports/informe_123.pdf", "raw", "authenticated", "", "1", "harmos/reports/informe_123.pdf"))
            `when`(cloudinaryService.extractFilenameFromUrl(report.fileUrl)).thenReturn("informe.pdf")
            `when`(cloudinaryService.getDocumentType("informe.pdf")).thenReturn("pdf")

            mockMvc.perform(get("/reports/50/file"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.filename").value("informe.pdf"))
                .andExpect(jsonPath("$.public_id").value("harmos/reports/informe_123.pdf"))
                .andExpect(jsonPath("$.resource_type").value("raw"))
                .andExpect(jsonPath("$.document_type").value("pdf"))
                .andExpect(jsonPath("$.url").value("https://view"))
                .andExpect(jsonPath("$.direct_url").value("https://view"))
                .andExpect(jsonPath("$.download_url").value("https://dl"))
            verify(cloudinaryService).expiringUrl(report.fileUrl, false)
            verify(cloudinaryService).expiringUrl(report.fileUrl, true)
        }

        @Test
        fun `returns 500 when Cloudinary throws`() {
            Fixtures.authenticateAs(admin)
            `when`(cloudinaryService.assetFromUrl(anyString())).thenThrow(RuntimeException("x"))
            mockMvc.perform(get("/reports/50/file")).andExpect(status().isInternalServerError)
        }
    }

    @Nested
    inner class Listing {
        private fun stubDoctorPage(page: Page<Report>) {
            `when`(
                reportService.getReportsForDoctorPaginated(
                    mAny(), nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType),
                    nullable(String::class.java), anyInt(), anyInt(), nullable(String::class.java), nullable(String::class.java)
                )
            ).thenReturn(page)
        }

        @ParameterizedTest(name = "GET {0}?{1}={2}")
        @CsvSource(
            "/reports,patientId,0", "/reports,specialtyId,-1", "/reports,doctorId,0",
            "/reports,page,-1", "/reports,size,0", "/reports,size,101",
            "/reports/all,patientId,0", "/reports/all,specialtyId,-1", "/reports/all,doctorId,0",
            "/reports/all,page,-1", "/reports/all,size,0", "/reports/all,size,101"
        )
        fun `returns 400 for invalid parameters`(path: String, param: String, value: String) {
            Fixtures.authenticateAs(author)
            mockMvc.perform(get(path).param(param, value)).andExpect(status().isBadRequest)
        }

        @Test
        fun `returns 400 when the title filter is too long`() {
            Fixtures.authenticateAs(author)
            mockMvc.perform(get("/reports").param("title", "x".repeat(256))).andExpect(status().isBadRequest)
            mockMvc.perform(get("/reports/all").param("title", "x".repeat(256))).andExpect(status().isBadRequest)
        }

        @Test
        fun `GET reports returns 401 without a user`() {
            mockMvc.perform(get("/reports")).andExpect(status().isUnauthorized)
        }

        @Test
        fun `GET reports empty result lists the applied filters`() {
            Fixtures.authenticateAs(author)
            stubDoctorPage(Page.empty())

            mockMvc.perform(get("/reports").param("patientId", "100").param("specialtyId", "1").param("doctorId", "10").param("title", "evo"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.message", containsString("paciente, especialidad, doctor, título")))
                .andExpect(jsonPath("$.totalElements").value(0))
        }

        @Test
        fun `GET reports empty without filters`() {
            Fixtures.authenticateAs(author)
            stubDoctorPage(Page.empty())
            mockMvc.perform(get("/reports")).andExpect(jsonPath("$.message").value("No se encontraron reportes"))
        }

        @Test
        fun `GET reports with results returns the page`() {
            Fixtures.authenticateAs(author)
            stubDoctorPage(PageImpl(listOf(report), PageRequest.of(0, 1), 3))

            mockMvc.perform(get("/reports").param("size", "1"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.reports", hasSize<Any>(1)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.hasPrevious").value(false))
        }

        @Test
        fun `GET reports maps IllegalArgumentException to 400 and other errors to 500`() {
            Fixtures.authenticateAs(author)
            `when`(
                reportService.getReportsForDoctorPaginated(
                    mAny(), nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType),
                    nullable(String::class.java), anyInt(), anyInt(), nullable(String::class.java), nullable(String::class.java)
                )
            ).thenThrow(IllegalArgumentException("sort")).thenThrow(RuntimeException("db"))

            mockMvc.perform(get("/reports")).andExpect(status().isBadRequest)
            mockMvc.perform(get("/reports")).andExpect(status().isInternalServerError)
        }

        @Test
        fun `GET reports all for an admin with results and empty with filters`() {
            Fixtures.authenticateAs(admin)
            `when`(
                reportService.getAllReportsPaginated(
                    nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType),
                    nullable(String::class.java), anyInt(), anyInt(), nullable(String::class.java), nullable(String::class.java)
                )
            ).thenReturn(PageImpl(listOf(report))).thenReturn(Page.empty()).thenThrow(IllegalArgumentException("x")).thenThrow(RuntimeException("y"))

            mockMvc.perform(get("/reports/all")).andExpect(status().isOk).andExpect(jsonPath("$.reports", hasSize<Any>(1)))
            mockMvc.perform(get("/reports/all").param("specialtyId", "1").param("doctorId", "2").param("title", "t"))
                .andExpect(jsonPath("$.message", containsString("especialidad, doctor, título")))
            mockMvc.perform(get("/reports/all")).andExpect(status().isBadRequest)
            mockMvc.perform(get("/reports/all")).andExpect(status().isInternalServerError)
        }

        @Test
        fun `GET reports all empty without filters`() {
            Fixtures.authenticateAs(admin)
            `when`(
                reportService.getAllReportsPaginated(
                    nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType), nullable(Long::class.javaObjectType),
                    nullable(String::class.java), anyInt(), anyInt(), nullable(String::class.java), nullable(String::class.java)
                )
            ).thenReturn(Page.empty())
            mockMvc.perform(get("/reports/all")).andExpect(jsonPath("$.message").value("No se encontraron reportes en el sistema"))
        }
    }
}
