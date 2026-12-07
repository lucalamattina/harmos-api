package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateReportRequest
import ar.edu.itba.harmos.dtos.requests.EditReportRequest
import ar.edu.itba.harmos.models.Notification
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.testutil.Fixtures
import ar.edu.itba.harmos.testutil.captor
import ar.edu.itba.harmos.testutil.captureK
import ar.edu.itba.harmos.testutil.listCaptor
import ar.edu.itba.harmos.testutil.mAny
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.Mockito.anyList
import org.mockito.Mockito.anyString
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.Specification
import org.springframework.mock.web.MockMultipartFile
import java.util.Optional

/** Alta, edición, borrado y listados de reportes con permisos (repositorios mockeados). */
class ReportServiceCrudTest {

    private lateinit var reportRepository: ReportRepository
    private lateinit var patientService: PatientService
    private lateinit var specialtyService: SpecialtyService
    private lateinit var cloudinaryService: CloudinaryService
    private lateinit var notificationService: NotificationService
    private lateinit var asyncNotificationService: AsyncNotificationService
    private lateinit var service: ReportService

    private val kine = Fixtures.specialty(1, "Kinesiología")
    private val fono = Fixtures.specialty(2, "Fonoaudiología")
    private val author = Fixtures.doctor(10, specialty = kine)
    private val colleague = Fixtures.doctor(11, specialty = fono)
    private val outsider = Fixtures.doctor(12, specialty = kine)
    private val admin = Fixtures.admin()
    private val patient = Fixtures.patient(100, mutableListOf(author, colleague))

    @BeforeEach
    fun setUp() {
        reportRepository = mock(ReportRepository::class.java)
        patientService = mock(PatientService::class.java)
        specialtyService = mock(SpecialtyService::class.java)
        cloudinaryService = mock(CloudinaryService::class.java)
        notificationService = mock(NotificationService::class.java)
        asyncNotificationService = mock(AsyncNotificationService::class.java)
        service = ReportService(
            reportRepository, patientService, specialtyService,
            cloudinaryService, notificationService, asyncNotificationService
        )
        `when`(reportRepository.save(mAny<Report>())).thenAnswer {
            val r = it.arguments[0] as Report
            // simula el id generado por la base
            Report(r.title, r.patient, r.doctor, r.specialty, r.fileUrl, r.date, id = if (r.id == -1L) 77L else r.id)
        }
        `when`(patientService.getPatientById(100L)).thenReturn(patient)
        `when`(specialtyService.getSpecialtyById(1L)).thenReturn(kine)
        `when`(specialtyService.getSpecialtyById(2L)).thenReturn(fono)
    }

    // ───────────────────────── create ─────────────────────────

    @Nested
    inner class Create {
        private val request = CreateReportRequest("Evolución", 100L, 1L)

        @Test
        fun `devuelve null si el paciente no existe`() {
            assertThat(service.createReportWithFile(request.copy(patientId = 999L), author, "url")).isNull()
            verify(reportRepository, never()).save(mAny<Report>())
        }

        @Test
        fun `devuelve null si la especialidad no existe`() {
            assertThat(service.createReportWithFile(request.copy(specialtyId = 999L), author, "url")).isNull()
        }

        @Test
        fun `rechaza a un doctor que no atiende al paciente`() {
            assertThatThrownBy { service.createReportWithFile(request, outsider, "url") }
                .isInstanceOf(IllegalAccessException::class.java)
                .hasMessageContaining("no tiene acceso a este paciente")
        }

        @Test
        fun `rechaza a un doctor sin esa especialidad`() {
            assertThatThrownBy { service.createReportWithFile(request, colleague, "url") }
                .isInstanceOf(IllegalAccessException::class.java)
                .hasMessageContaining("especialidad")
        }

        @Test
        fun `el admin puede crear aunque no este asignado`() {
            val saved = service.createReportWithFile(request, admin, "url")
            assertThat(saved).isNotNull
            assertThat(saved!!.doctor).isEqualTo(admin)
        }

        @Test
        fun `guarda el reporte y notifica a los otros doctores del paciente`() {
            val saved = service.createReportWithFile(request, author, "https://cdn/r.pdf")!!

            assertThat(saved.id).isEqualTo(77L)
            assertThat(saved.fileUrl).isEqualTo("https://cdn/r.pdf")

            val notifications = listCaptor<Notification>()
            verify(notificationService).createBatch(notifications.captureK())
            val sent = notifications.value
            assertThat(sent.map { it.user }).containsExactly(colleague)
            assertThat(sent.single().reportId).isEqualTo(77L)
            assertThat(sent.single().message).contains("Juan Pérez").contains("Evolución")
            verify(asyncNotificationService).sendReportCreatedEmailAsync(mAny(), anyList(), mAny())
        }

        @Test
        fun `no notifica si el autor es el unico doctor`() {
            `when`(patientService.getPatientById(101L)).thenReturn(Fixtures.patient(101, mutableListOf(author)))

            service.createReportWithFile(request.copy(patientId = 101L), author, "url")

            verifyNoInteractions(notificationService, asyncNotificationService)
        }

        @Test
        fun `si fallan las notificaciones el reporte igual se crea`() {
            `when`(notificationService.createBatch(anyList())).thenThrow(RuntimeException("db"))

            assertThat(service.createReportWithFile(request, author, "url")).isNotNull
        }
    }

    // ───────────────────────── update ─────────────────────────

    @Nested
    inner class Update {
        private val existing = Fixtures.report(50, author, patient, kine, "https://res.cloudinary.com/c/raw/upload/v1/old.pdf")

        @BeforeEach
        fun stubExisting() {
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(existing))
        }

        @Test
        fun `devuelve null si el reporte no existe`() {
            `when`(reportRepository.findById(9L)).thenReturn(Optional.empty())
            assertThat(service.updateReport(9L, EditReportRequest(title = "x"), author)).isNull()
        }

        @Test
        fun `cambiar solo el titulo conserva paciente especialidad archivo y fecha`() {
            val updated = service.updateReport(50L, EditReportRequest(title = "Nuevo"), author)!!

            assertThat(updated.title).isEqualTo("Nuevo")
            assertThat(updated.patient).isEqualTo(patient)
            assertThat(updated.specialty).isEqualTo(kine)
            assertThat(updated.fileUrl).isEqualTo(existing.fileUrl)
            assertThat(updated.date).isEqualTo(existing.date)
            assertThat(updated.id).isEqualTo(50L)
            // el autor edita su propio reporte: no se notifica a sí mismo
            verifyNoInteractions(notificationService, asyncNotificationService)
        }

        @Test
        fun `paciente nuevo inexistente lanza IllegalArgumentException`() {
            assertThatThrownBy { service.updateReport(50L, EditReportRequest(patientId = 999L), author) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("Paciente")
        }

        @Test
        fun `paciente nuevo no asignado al doctor lanza IllegalAccessException`() {
            `when`(patientService.getPatientById(200L)).thenReturn(Fixtures.patient(200, mutableListOf(colleague)))

            assertThatThrownBy { service.updateReport(50L, EditReportRequest(patientId = 200L), author) }
                .isInstanceOf(IllegalAccessException::class.java)
        }

        @Test
        fun `admin puede mover el reporte a cualquier paciente y especialidad`() {
            val other = Fixtures.patient(200, mutableListOf(colleague))
            `when`(patientService.getPatientById(200L)).thenReturn(other)

            val updated = service.updateReport(50L, EditReportRequest(patientId = 200L, specialtyId = 2L), admin)!!

            assertThat(updated.patient).isEqualTo(other)
            assertThat(updated.specialty).isEqualTo(fono)
        }

        @Test
        fun `especialidad inexistente lanza IllegalArgumentException`() {
            assertThatThrownBy { service.updateReport(50L, EditReportRequest(specialtyId = 999L), author) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("Especialidad")
        }

        @Test
        fun `especialidad ajena al doctor lanza IllegalAccessException`() {
            assertThatThrownBy { service.updateReport(50L, EditReportRequest(specialtyId = 2L), author) }
                .isInstanceOf(IllegalAccessException::class.java)
        }

        @Test
        fun `si edita otro doctor se notifica al autor`() {
            service.updateReport(50L, EditReportRequest(title = "Editado"), colleague)

            val n = captor<Notification>()
            verify(notificationService).create(n.captureK())
            assertThat(n.value.user).isEqualTo(author)
            assertThat(n.value.message).contains("Editado")
            verify(asyncNotificationService).sendReportModifiedEmailAsync(mAny(), mAny())
        }

        @Test
        fun `si falla la notificacion de edicion el reporte igual se guarda`() {
            `when`(notificationService.create(mAny())).thenThrow(RuntimeException("db"))

            assertThat(service.updateReport(50L, EditReportRequest(title = "E"), colleague)).isNotNull
        }

        @Test
        fun `archivo nuevo pdf se sube como documento y se borra el anterior`() {
            val pdf = MockMultipartFile("file", "nuevo.pdf", "application/pdf", ByteArray(10))
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("https://cdn/nuevo.pdf")
            `when`(cloudinaryService.deleteFileEnhanced(existing.fileUrl, "raw")).thenReturn(true)

            val updated = service.updateReport(50L, EditReportRequest(), author, pdf)!!

            assertThat(updated.fileUrl).isEqualTo("https://cdn/nuevo.pdf")
            verify(cloudinaryService).deleteFileEnhanced(existing.fileUrl, "raw")
            verify(cloudinaryService, never()).uploadImage(mAny(), anyString())
        }

        @Test
        fun `archivo nuevo png se sube como imagen aunque falle borrar el anterior`() {
            val png = MockMultipartFile("file", "foto.png", "image/png", ByteArray(10))
            `when`(cloudinaryService.uploadImage(mAny(), anyString())).thenReturn("https://cdn/foto.png")
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenReturn(false)

            assertThat(service.updateReport(50L, EditReportRequest(), author, png)!!.fileUrl).isEqualTo("https://cdn/foto.png")
        }

        @Test
        fun `una excepcion al borrar el anterior no impide el reemplazo`() {
            val png = MockMultipartFile("file", "foto.jpg", "image/jpeg", ByteArray(10))
            `when`(cloudinaryService.uploadImage(mAny(), anyString())).thenReturn("https://cdn/foto.jpg")
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenThrow(RuntimeException("x"))

            assertThat(service.updateReport(50L, EditReportRequest(), author, png)!!.fileUrl).isEqualTo("https://cdn/foto.jpg")
        }

        @Test
        fun `upload que devuelve URL vacia o falla se convierte en RuntimeException`() {
            val pdf = MockMultipartFile("file", "nuevo.pdf", "application/pdf", ByteArray(10))
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("")

            assertThatThrownBy { service.updateReport(50L, EditReportRequest(), author, pdf) }
                .isInstanceOf(RuntimeException::class.java)
                .hasMessageContaining("Error al actualizar el archivo")
            verify(reportRepository, never()).save(mAny<Report>())
        }

        @Test
        fun `archivo vacio se ignora`() {
            val empty = MockMultipartFile("file", "x.pdf", "application/pdf", ByteArray(0))

            assertThat(service.updateReport(50L, EditReportRequest(), author, empty)!!.fileUrl).isEqualTo(existing.fileUrl)
            verifyNoInteractions(cloudinaryService)
        }
    }

    // ───────────────────────── delete ─────────────────────────

    @Nested
    inner class Delete {
        @Test
        fun `devuelve false si no existe`() {
            `when`(reportRepository.findById(9L)).thenReturn(Optional.empty())
            assertThat(service.deleteReport(9L, author)).isFalse
        }

        @Test
        fun `borra el archivo y el reporte`() {
            val r = Fixtures.report(50, author, patient)
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(r))
            `when`(cloudinaryService.deleteFileEnhanced(r.fileUrl, "raw")).thenReturn(true)

            assertThat(service.deleteReport(50L, author)).isTrue
            verify(reportRepository).deleteById(50L)
        }

        @Test
        fun `si Cloudinary falla igual borra el reporte`() {
            val r = Fixtures.report(50, author, patient)
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(r))
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenReturn(false)
            assertThat(service.deleteReport(50L, author)).isTrue

            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenThrow(RuntimeException("x"))
            assertThat(service.deleteReport(50L, author)).isTrue
        }

        @Test
        fun `si falla la base devuelve false`() {
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(Fixtures.report(50, author, patient)))
            doThrow(RuntimeException("fk")).`when`(reportRepository).deleteById(50L)

            assertThat(service.deleteReport(50L, author)).isFalse
        }
    }

    // ───────────────────────── listados ─────────────────────────

    @Nested
    inner class Listing {
        private val own = Fixtures.report(1, author, patient)
        private val foreignPatient = Fixtures.patient(300, mutableListOf(outsider))
        private val foreign = Fixtures.report(2, outsider, foreignPatient)

        @Test
        fun `isDoctorAssignedToPatient`() {
            assertThat(service.isDoctorAssignedToPatient(author, 100L)).isTrue
            assertThat(service.isDoctorAssignedToPatient(outsider, 100L)).isFalse
            assertThat(service.isDoctorAssignedToPatient(author, 999L)).isFalse
        }

        @Test
        fun `getReportsForDoctor sin filtros devuelve los propios`() {
            `when`(reportRepository.findByDoctorIdOrderByDateDesc(10L)).thenReturn(listOf(own))
            assertThat(service.getReportsForDoctor(author)).containsExactly(own)
        }

        @Test
        fun `getReportsForDoctor por paciente filtra los que no puede ver`() {
            `when`(reportRepository.findByPatientIdOrderByDateDesc(100L)).thenReturn(listOf(own, foreign))
            assertThat(service.getReportsForDoctor(colleague, patientId = 100L)).containsExactly(own)
        }

        @Test
        fun `getReportsForDoctor por especialidad filtra los que no puede ver`() {
            `when`(reportRepository.findBySpecialtyId(1L)).thenReturn(listOf(own, foreign))
            assertThat(service.getReportsForDoctor(outsider, specialtyId = 1L)).containsExactly(foreign)
        }

        @Test
        fun `getReportsForDoctor por paciente y especialidad`() {
            `when`(reportRepository.findByPatientIdAndSpecialtyIdOrderByDateDesc(100L, 1L)).thenReturn(listOf(own))
            assertThat(service.getReportsForDoctor(outsider, 100L, 1L)).isEmpty()
            assertThat(service.getReportsForDoctor(author, 100L, 1L)).containsExactly(own)
        }

        @Suppress("UNCHECKED_CAST")
        private fun anySpec(): Specification<Report> = mAny(Specification::class.java) as Specification<Report>

        @Test
        fun `las sobrecargas con Pageable pasan el pageable tal cual`() {
            val pageable = PageRequest.of(3, 7)
            `when`(reportRepository.findAll(anySpec(), mAny<Pageable>())).thenReturn(PageImpl(listOf(own)))

            assertThat(service.getAllReportsPaginated(title = "  evo ", pageable = pageable).content).containsExactly(own)
            assertThat(service.getReportsForDoctorPaginated(author, title = "", pageable = pageable).content).containsExactly(own)

            val p = captor<Pageable>()
            verify(reportRepository, org.mockito.Mockito.times(2)).findAll(anySpec(), p.captureK())
            assertThat(p.allValues).allMatch { it == pageable }
        }

        @Test
        fun `getReportsForDoctorPaginated normaliza direccion invalida a DESC`() {
            `when`(reportRepository.findAll(anySpec(), mAny<Pageable>())).thenReturn(PageImpl(emptyList()))

            service.getReportsForDoctorPaginated(author, sortBy = "title", sortDirection = "sideways")

            val p = captor<Pageable>()
            verify(reportRepository).findAll(anySpec(), p.captureK())
            val order = p.value.sort.getOrderFor("title")!!
            assertThat(order.isDescending).isTrue
            assertThat(order.isIgnoreCase).isTrue
        }
    }
}
