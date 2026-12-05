package ar.edu.itba.harmos.app.config

import ar.edu.itba.harmos.app.config.demo.DemoAssetUploader
import ar.edu.itba.harmos.app.config.demo.DemoData
import ar.edu.itba.harmos.models.AppUserRole
import ar.edu.itba.harmos.persistence.AnnouncementRepository
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.NotificationRepository
import ar.edu.itba.harmos.persistence.PatientRepository
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.persistence.ScheduleRepository
import ar.edu.itba.harmos.persistence.SpecialtyRepository
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.annotation.DirtiesContext
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DataInitializerTest {

    @MockBean private lateinit var uploader: DemoAssetUploader

    @Autowired private lateinit var dataInitializer: DataInitializer
    @Autowired private lateinit var specialtyRepository: SpecialtyRepository
    @Autowired private lateinit var appUserRepository: AppUserRepository
    @Autowired private lateinit var patientRepository: PatientRepository
    @Autowired private lateinit var scheduleRepository: ScheduleRepository
    @Autowired private lateinit var announcementRepository: AnnouncementRepository
    @Autowired private lateinit var reportRepository: ReportRepository
    @Autowired private lateinit var notificationRepository: NotificationRepository
    @Autowired private lateinit var passwordEncoder: PasswordEncoder
    @Autowired private lateinit var tx: TransactionTemplate

    @BeforeEach
    fun uploadsSucceed() {
        `when`(uploader.uploadImage(anyString(), anyString())).thenReturn("https://res.test/img.png")
        `when`(uploader.uploadDocument(anyString(), anyString())).thenReturn("https://res.test/doc.pdf")
    }

    private fun counts() = listOf(
        specialtyRepository.count(), appUserRepository.count(), patientRepository.count(), scheduleRepository.count(),
        announcementRepository.count(), reportRepository.count(), notificationRepository.count()
    )

    private val expectedCounts = listOf(
        DemoData.specialties.size, DemoData.users.size, DemoData.patients.size, DemoData.schedules.size,
        DemoData.announcements.size, DemoData.reports.size, DemoData.notifications.size
    ).map { it.toLong() }

    @Test
    fun `seed persists the catalog`() {
        dataInitializer.seed()

        assertThat(counts()).isEqualTo(expectedCounts)
        tx.execute {
            val admin = appUserRepository.findByEmail("admin1@harmos.example.com")!!
            assertThat(admin.roles.map { it.role }).containsExactly(AppUserRole.ADMINISTRATOR.roleName)
            val juror = appUserRepository.findByEmail("jurado1@harmos.example.com")!!
            assertThat(passwordEncoder.matches("harmos2026", juror.password)).isTrue()
            assertThat(juror.roles.map { it.role }).containsExactly(AppUserRole.DOCTOR.roleName)
            assertThat(juror.specialty!!.name).isEqualTo("Psicopedagogía")
        }
        assertThat(tx.execute { announcementRepository.findAll().flatMap { it.images } }).isNotEmpty()
        assertThat(reportRepository.findAll()).allMatch { it.fileUrl == "https://res.test/doc.pdf" }
    }

    @Test
    fun `seed twice leaves the same counts`() {
        dataInitializer.seed()
        dataInitializer.seed()

        assertThat(counts()).isEqualTo(expectedCounts)
    }

    @Test
    fun `reports whose file upload fails are skipped together with their notifications`() {
        `when`(uploader.uploadDocument(anyString(), anyString())).thenReturn(null)

        dataInitializer.seed()

        assertThat(reportRepository.count()).isZero()
        assertThat(notificationRepository.findAll()).allMatch { it.reportId == null }
        assertThat(notificationRepository.count())
            .isEqualTo(DemoData.notifications.count { it.reportKey == null }.toLong())
        assertThat(announcementRepository.count()).isEqualTo(DemoData.announcements.size.toLong())
        assertThat(tx.execute { announcementRepository.findAll().flatMap { it.files } }).isEmpty()
        assertThat(patientRepository.count()).isEqualTo(DemoData.patients.size.toLong())
    }

    @Test
    fun `announcement and report dates are daysAgo before now`() {
        dataInitializer.seed()
        val now = LocalDateTime.now()

        announcementRepository.findAll().forEach { a ->
            val expected = DemoData.announcements.single { it.title == a.title }.daysAgo
            assertThat(a.date).isCloseTo(now.minusDays(expected), within(1, ChronoUnit.MINUTES))
        }
        reportRepository.findAll().forEach { r ->
            val expected = DemoData.reports.single { it.title == r.title && it.fileResource.isNotEmpty() && matches(it.patientKey, r.patient.id) }.daysAgo
            assertThat(r.date).isCloseTo(now.minusDays(expected), within(1, ChronoUnit.MINUTES))
        }
    }

    private fun matches(patientKey: String, patientId: Long): Boolean = tx.execute {
        val p = patientRepository.findById(patientId).get()
        val demo = DemoData.patients.single { it.key == patientKey }
        p.firstName == demo.firstName && p.lastName == demo.lastName
    }!!
}
