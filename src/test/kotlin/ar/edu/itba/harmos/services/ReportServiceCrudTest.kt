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
            Report(r.title, r.patient, r.doctor, r.specialty, r.fileUrl, r.date, id = if (r.id == -1L) 77L else r.id)
        }
        `when`(patientService.getPatientById(100L)).thenReturn(patient)
        `when`(specialtyService.getSpecialtyById(1L)).thenReturn(kine)
        `when`(specialtyService.getSpecialtyById(2L)).thenReturn(fono)
    }

    @Nested
    inner class Create {
        private val request = CreateReportRequest("Evolución", 100L, 1L)

        @Test
        fun `returns null when the patient does not exist`() {
            assertThat(service.createReportWithFile(request.copy(patientId = 999L), author, "url")).isNull()
            verify(reportRepository, never()).save(mAny<Report>())
        }

        @Test
        fun `returns null when the specialty does not exist`() {
            assertThat(service.createReportWithFile(request.copy(specialtyId = 999L), author, "url")).isNull()
        }

        @Test
        fun `rejects a doctor not assigned to the patient`() {
            assertThatThrownBy { service.createReportWithFile(request, outsider, "url") }
                .isInstanceOf(IllegalAccessException::class.java)
                .hasMessageContaining("no tiene acceso a este paciente")
        }

        @Test
        fun `rejects a doctor without that specialty`() {
            assertThatThrownBy { service.createReportWithFile(request, colleague, "url") }
                .isInstanceOf(IllegalAccessException::class.java)
                .hasMessageContaining("especialidad")
        }

        @Test
        fun `admin can create even when not assigned`() {
            val saved = service.createReportWithFile(request, admin, "url")
            assertThat(saved).isNotNull
            assertThat(saved!!.doctor).isEqualTo(admin)
        }

        @Test
        fun `saves the report and notifies the patient's other doctors`() {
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
        fun `does not notify when the author is the only doctor`() {
            `when`(patientService.getPatientById(101L)).thenReturn(Fixtures.patient(101, mutableListOf(author)))

            service.createReportWithFile(request.copy(patientId = 101L), author, "url")

            verifyNoInteractions(notificationService, asyncNotificationService)
        }

        @Test
        fun `creates the report even if notifications fail`() {
            `when`(notificationService.createBatch(anyList())).thenThrow(RuntimeException("db"))

            assertThat(service.createReportWithFile(request, author, "url")).isNotNull
        }
    }

    @Nested
    inner class Update {
        private val existing = Fixtures.report(50, author, patient, kine, "https://res.cloudinary.com/c/raw/upload/v1/old.pdf")

        @BeforeEach
        fun stubExisting() {
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(existing))
        }

        @Test
        fun `returns null when the report does not exist`() {
            `when`(reportRepository.findById(9L)).thenReturn(Optional.empty())
            assertThat(service.updateReport(9L, EditReportRequest(title = "x"), author)).isNull()
        }

        @Test
        fun `changing only the title keeps patient, specialty, file and date`() {
            val updated = service.updateReport(50L, EditReportRequest(title = "Nuevo"), author)!!

            assertThat(updated.title).isEqualTo("Nuevo")
            assertThat(updated.patient).isEqualTo(patient)
            assertThat(updated.specialty).isEqualTo(kine)
            assertThat(updated.fileUrl).isEqualTo(existing.fileUrl)
            assertThat(updated.date).isEqualTo(existing.date)
            assertThat(updated.id).isEqualTo(50L)
            verifyNoInteractions(notificationService, asyncNotificationService)
        }

        @Test
        fun `unknown new patient throws IllegalArgumentException`() {
            assertThatThrownBy { service.updateReport(50L, EditReportRequest(patientId = 999L), author) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("Paciente")
        }

        @Test
        fun `new patient not assigned to the doctor throws IllegalAccessException`() {
            `when`(patientService.getPatientById(200L)).thenReturn(Fixtures.patient(200, mutableListOf(colleague)))

            assertThatThrownBy { service.updateReport(50L, EditReportRequest(patientId = 200L), author) }
                .isInstanceOf(IllegalAccessException::class.java)
        }

        @Test
        fun `admin can move the report to any patient and specialty`() {
            val other = Fixtures.patient(200, mutableListOf(colleague))
            `when`(patientService.getPatientById(200L)).thenReturn(other)

            val updated = service.updateReport(50L, EditReportRequest(patientId = 200L, specialtyId = 2L), admin)!!

            assertThat(updated.patient).isEqualTo(other)
            assertThat(updated.specialty).isEqualTo(fono)
        }

        @Test
        fun `unknown specialty throws IllegalArgumentException`() {
            assertThatThrownBy { service.updateReport(50L, EditReportRequest(specialtyId = 999L), author) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("Especialidad")
        }

        @Test
        fun `specialty the doctor does not have throws IllegalAccessException`() {
            assertThatThrownBy { service.updateReport(50L, EditReportRequest(specialtyId = 2L), author) }
                .isInstanceOf(IllegalAccessException::class.java)
        }

        @Test
        fun `notifies the author when another doctor edits`() {
            service.updateReport(50L, EditReportRequest(title = "Editado"), colleague)

            val n = captor<Notification>()
            verify(notificationService).create(n.captureK())
            assertThat(n.value.user).isEqualTo(author)
            assertThat(n.value.message).contains("Editado")
            verify(asyncNotificationService).sendReportModifiedEmailAsync(mAny(), mAny())
        }

        @Test
        fun `saves the report even if the edit notification fails`() {
            `when`(notificationService.create(mAny())).thenThrow(RuntimeException("db"))

            assertThat(service.updateReport(50L, EditReportRequest(title = "E"), colleague)).isNotNull
        }

        @Test
        fun `new pdf file is uploaded as a document and the old one is deleted`() {
            val pdf = MockMultipartFile("file", "nuevo.pdf", "application/pdf", ByteArray(10))
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("https://cdn/nuevo.pdf")
            `when`(cloudinaryService.deleteFileEnhanced(existing.fileUrl, "raw")).thenReturn(true)

            val updated = service.updateReport(50L, EditReportRequest(), author, pdf)!!

            assertThat(updated.fileUrl).isEqualTo("https://cdn/nuevo.pdf")
            verify(cloudinaryService).deleteFileEnhanced(existing.fileUrl, "raw")
            verify(cloudinaryService, never()).uploadImage(mAny(), anyString())
        }

        @Test
        fun `new png file is uploaded as an image even if deleting the old one fails`() {
            val png = MockMultipartFile("file", "foto.png", "image/png", ByteArray(10))
            `when`(cloudinaryService.uploadImage(mAny(), anyString())).thenReturn("https://cdn/foto.png")
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenReturn(false)

            assertThat(service.updateReport(50L, EditReportRequest(), author, png)!!.fileUrl).isEqualTo("https://cdn/foto.png")
        }

        @Test
        fun `an exception deleting the old file does not prevent the replacement`() {
            val png = MockMultipartFile("file", "foto.jpg", "image/jpeg", ByteArray(10))
            `when`(cloudinaryService.uploadImage(mAny(), anyString())).thenReturn("https://cdn/foto.jpg")
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenThrow(RuntimeException("x"))

            assertThat(service.updateReport(50L, EditReportRequest(), author, png)!!.fileUrl).isEqualTo("https://cdn/foto.jpg")
        }

        @Test
        fun `upload returning a blank URL becomes a RuntimeException`() {
            val pdf = MockMultipartFile("file", "nuevo.pdf", "application/pdf", ByteArray(10))
            `when`(cloudinaryService.uploadDocument(mAny(), anyString())).thenReturn("")

            assertThatThrownBy { service.updateReport(50L, EditReportRequest(), author, pdf) }
                .isInstanceOf(RuntimeException::class.java)
                .hasMessageContaining("Error al actualizar el archivo")
            verify(reportRepository, never()).save(mAny<Report>())
        }

        @Test
        fun `empty file is ignored`() {
            val empty = MockMultipartFile("file", "x.pdf", "application/pdf", ByteArray(0))

            assertThat(service.updateReport(50L, EditReportRequest(), author, empty)!!.fileUrl).isEqualTo(existing.fileUrl)
            verifyNoInteractions(cloudinaryService)
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `returns false when it does not exist`() {
            `when`(reportRepository.findById(9L)).thenReturn(Optional.empty())
            assertThat(service.deleteReport(9L, author)).isFalse
        }

        @Test
        fun `deletes the file and the report`() {
            val r = Fixtures.report(50, author, patient)
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(r))
            `when`(cloudinaryService.deleteFileEnhanced(r.fileUrl, "raw")).thenReturn(true)

            assertThat(service.deleteReport(50L, author)).isTrue
            verify(reportRepository).deleteById(50L)
        }

        @Test
        fun `deletes the report even if Cloudinary fails`() {
            val r = Fixtures.report(50, author, patient)
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(r))
            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenReturn(false)
            assertThat(service.deleteReport(50L, author)).isTrue

            `when`(cloudinaryService.deleteFileEnhanced(anyString(), anyString())).thenThrow(RuntimeException("x"))
            assertThat(service.deleteReport(50L, author)).isTrue
        }

        @Test
        fun `returns false when the database fails`() {
            `when`(reportRepository.findById(50L)).thenReturn(Optional.of(Fixtures.report(50, author, patient)))
            doThrow(RuntimeException("fk")).`when`(reportRepository).deleteById(50L)

            assertThat(service.deleteReport(50L, author)).isFalse
        }
    }

    @Nested
    inner class Listing {
        private val own = Fixtures.report(1, author, patient)
        private val foreignPatient = Fixtures.patient(300, mutableListOf(outsider))
        private val foreign = Fixtures.report(2, outsider, foreignPatient)

        @Test
        fun `isDoctorAssignedToPatient checks the assignment`() {
            assertThat(service.isDoctorAssignedToPatient(author, 100L)).isTrue
            assertThat(service.isDoctorAssignedToPatient(outsider, 100L)).isFalse
            assertThat(service.isDoctorAssignedToPatient(author, 999L)).isFalse
        }

        @Test
        fun `getReportsForDoctor without filters returns the doctor's own reports`() {
            `when`(reportRepository.findByDoctorIdOrderByDateDesc(10L)).thenReturn(listOf(own))
            assertThat(service.getReportsForDoctor(author)).containsExactly(own)
        }

        @Test
        fun `getReportsForDoctor by patient filters out inaccessible reports`() {
            `when`(reportRepository.findByPatientIdOrderByDateDesc(100L)).thenReturn(listOf(own, foreign))
            assertThat(service.getReportsForDoctor(colleague, patientId = 100L)).containsExactly(own)
        }

        @Test
        fun `getReportsForDoctor by specialty filters out inaccessible reports`() {
            `when`(reportRepository.findBySpecialtyId(1L)).thenReturn(listOf(own, foreign))
            assertThat(service.getReportsForDoctor(outsider, specialtyId = 1L)).containsExactly(foreign)
        }

        @Test
        fun `getReportsForDoctor by patient and specialty`() {
            `when`(reportRepository.findByPatientIdAndSpecialtyIdOrderByDateDesc(100L, 1L)).thenReturn(listOf(own))
            assertThat(service.getReportsForDoctor(outsider, 100L, 1L)).isEmpty()
            assertThat(service.getReportsForDoctor(author, 100L, 1L)).containsExactly(own)
        }

        @Suppress("UNCHECKED_CAST")
        private fun anySpec(): Specification<Report> = mAny(Specification::class.java) as Specification<Report>

        @Test
        fun `Pageable overloads pass the pageable through`() {
            val pageable = PageRequest.of(3, 7)
            `when`(reportRepository.findAll(anySpec(), mAny<Pageable>())).thenReturn(PageImpl(listOf(own)))

            assertThat(service.getAllReportsPaginated(title = "  evo ", pageable = pageable).content).containsExactly(own)
            assertThat(service.getReportsForDoctorPaginated(author, title = "", pageable = pageable).content).containsExactly(own)

            val p = captor<Pageable>()
            verify(reportRepository, org.mockito.Mockito.times(2)).findAll(anySpec(), p.captureK())
            assertThat(p.allValues).allMatch { it == pageable }
        }

        @Test
        fun `getReportsForDoctorPaginated normalizes an invalid direction to DESC`() {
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
