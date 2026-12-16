package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.EmailTemplate
import ar.edu.itba.harmos.models.Notification
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.models.Specialty
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mockingDetails
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class AsyncNotificationServiceTest {

    @Mock private lateinit var notificationService: NotificationService
    @Mock private lateinit var appUserService: AppUserService
    @Mock private lateinit var emailService: EmailService

    private lateinit var service: AsyncNotificationService

    // Arguments of every recorded call to `method` on `mock` (avoids Mockito matchers, which clash with Kotlin non-null params).
    private fun callsTo(mock: Any, method: String): List<Array<Any?>> =
        mockingDetails(mock).invocations.filter { it.method.name == method }.map { it.arguments }

    private val specialty = Specialty(name = "Psicología", id = 1L)
    private val author = user(1L, "autora@test.com")
    private val recipient = user(2L, "destinatario@test.com")

    private fun user(id: Long, email: String) =
        AppUser(email = email, password = "x", firstName = "Nombre$id", lastName = "Apellido", phone = "0", id = id)

    private fun report(doctor: AppUser) = Report(
        title = "Informe trimestral",
        patient = Patient("Juan", "Gómez", "0", PatientStatus.ACTIVE, mutableListOf(), emptyList(), 5L),
        doctor = doctor,
        specialty = specialty,
        fileUrl = "https://res.test/file.pdf",
        id = 42L
    )

    @BeforeEach
    fun setUp() {
        service = AsyncNotificationService(notificationService, appUserService, emailService, "https://web.test")
    }

    @Test
    fun `announcement notification message is in Spanish`() {
        val announcement = Announcement(
            title = "Reunión", content = "Contenido", date = LocalDateTime.now(),
            specialties = mutableSetOf(specialty), createdBy = author, id = 7L
        )
        `when`(appUserService.findUsersBySpecialties(listOf(specialty), 0, 100)).thenReturn(listOf(author, recipient))

        service.processAnnouncementNotificationsAsync(announcement, listOf(specialty), author)

        val batches = callsTo(notificationService, "createBatch")
        assertThat(batches).hasSize(1)
        @Suppress("UNCHECKED_CAST")
        val notifications = batches[0][0] as List<Notification>
        assertThat(notifications).hasSize(1)
        assertThat(notifications[0].message).isEqualTo("Nuevo anuncio: Reunión")
    }

    @Test
    fun `announcement email names the specialties, or says it is for all of them`() {
        fun emailFor(specialties: MutableSet<Specialty>) = Announcement(
            title = "Reunión", content = "Contenido", date = LocalDateTime.now(),
            specialties = specialties, createdBy = author, id = 7L
        ).let { service.sendAnnouncementEmailsAsync(it, listOf(recipient)) }

        emailFor(mutableSetOf(specialty))
        emailFor(mutableSetOf())

        val (targeted, general) = callsTo(emailService, "sendBatch").map { (it[1] as EmailTemplate).body }
        assertThat(targeted).contains("Psicología").doesNotContain("Todas las especialidades")
        assertThat(general).contains("Todas las especialidades")
    }

    @Test
    fun `report created email links to reports page`() {
        service.sendReportCreatedEmailAsync(report(author), listOf(recipient), author)

        val calls = callsTo(emailService, "sendBatch")
        assertThat(calls).hasSize(1)
        assertThat(calls[0][0]).isEqualTo(listOf(recipient.email))
        val body = (calls[0][1] as EmailTemplate).body
        assertThat(body).contains("https://web.test/reports")
        assertThat(body).doesNotContain("https://web.test/reports/")
    }

    @Test
    fun `report modified email links to reports page`() {
        service.sendReportModifiedEmailAsync(report(author), recipient)

        val calls = callsTo(emailService, "sendEmail")
        assertThat(calls).hasSize(1)
        assertThat(calls[0][0]).isEqualTo(author.email)
        val body = (calls[0][1] as EmailTemplate).body
        assertThat(body).contains("https://web.test/reports")
        assertThat(body).doesNotContain("https://web.test/reports/")
    }
}
