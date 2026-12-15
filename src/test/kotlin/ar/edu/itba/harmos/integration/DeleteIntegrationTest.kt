package ar.edu.itba.harmos.integration

import ar.edu.itba.harmos.common.constants.SecurityConstants
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Comment
import ar.edu.itba.harmos.models.Notification
import ar.edu.itba.harmos.models.PasswordResetToken
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.models.Role
import ar.edu.itba.harmos.models.Schedule
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.persistence.AnnouncementRepository
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.NotificationRepository
import ar.edu.itba.harmos.persistence.PasswordResetTokenRepository
import ar.edu.itba.harmos.persistence.PatientRepository
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.persistence.RoleRepository
import ar.edu.itba.harmos.persistence.ScheduleRepository
import ar.edu.itba.harmos.persistence.SpecialtyRepository
import ar.edu.itba.harmos.services.CloudinaryService
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.security.Keys
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.after
import org.mockito.Mockito.never
import org.mockito.Mockito.timeout
import org.mockito.Mockito.verify
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.support.TransactionTemplate
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.Date
import java.util.UUID
import javax.persistence.EntityManager

// Not @Transactional: each request has to commit so partial writes are visible.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
class DeleteIntegrationTest {
    @MockBean private lateinit var cloudinaryService: CloudinaryService
    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate
    @Autowired private lateinit var announcementRepository: AnnouncementRepository
    @Autowired private lateinit var appUserRepository: AppUserRepository
    @Autowired private lateinit var notificationRepository: NotificationRepository
    @Autowired private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository
    @Autowired private lateinit var patientRepository: PatientRepository
    @Autowired private lateinit var reportRepository: ReportRepository
    @Autowired private lateinit var roleRepository: RoleRepository
    @Autowired private lateinit var scheduleRepository: ScheduleRepository
    @Autowired private lateinit var specialtyRepository: SpecialtyRepository

    private lateinit var admin: AppUser
    private lateinit var specialty: Specialty
    private lateinit var doctor: AppUser
    private lateinit var otherDoctor: AppUser
    private lateinit var patient: Patient
    private lateinit var otherPatient: Patient
    private lateinit var doctorSchedule: Schedule
    private lateinit var otherSchedule: Schedule

    @BeforeEach
    fun setUp() {
        specialty = specialtyRepository.save(Specialty("Specialty ${UUID.randomUUID()}"))
        admin = user("ADMINISTRATOR")
        doctor = user("DOCTOR")
        otherDoctor = user("DOCTOR")
        patient = patientRepository.save(
            Patient("Juan", "Pérez", "1", PatientStatus.ACTIVE, mutableListOf(doctor, otherDoctor), emptyList())
        )
        otherPatient = patientRepository.save(
            Patient("María", "López", "2", PatientStatus.ACTIVE, mutableListOf(otherDoctor), emptyList())
        )
        doctorSchedule = schedule(doctor, patient)
        otherSchedule = schedule(otherDoctor, otherPatient)
    }

    private fun user(roleName: String): AppUser {
        val role = roleRepository.findByRole(roleName) ?: roleRepository.save(Role(roleName))
        return appUserRepository.save(
            AppUser("${UUID.randomUUID()}@t.com", "x", "Ana", "Gómez", "1", specialty, mutableSetOf(role))
        )
    }

    private fun schedule(doctor: AppUser, patient: Patient) =
        scheduleRepository.save(Schedule(DayOfWeek.MONDAY, 9, 0, 10, 0, doctor, patient))

    private fun report(doctor: AppUser, patient: Patient, fileUrl: String = "url") =
        reportRepository.save(Report("Evolución", patient, doctor, specialty, fileUrl))

    private fun notification(user: AppUser) = notificationRepository.save(Notification("Nuevo informe", user = user))

    private fun announcement(author: AppUser) = announcementRepository.save(
        Announcement(
            "Title", "Content", LocalDateTime.now(), mutableSetOf(specialty), author,
            mutableListOf("image-of-${author.id}"), mutableListOf("file-of-${author.id}")
        )
    )

    private fun doctorIdsOf(patient: Patient) = transactionTemplate.execute {
        patientRepository.findById(patient.id).get().doctors.map { it.id }
    }

    private fun deleteAsAdmin(path: String): ResultActions {
        val token = Jwts.builder()
            .setSubject(admin.id.toString())
            .claim("email", admin.email)
            .claim("roles", listOf("ADMINISTRATOR"))
            .setExpiration(Date(System.currentTimeMillis() + 60_000))
            .signWith(Keys.hmacShaKeyFor(SecurityConstants.KEY.toByteArray()), SignatureAlgorithm.HS512)
            .compact()
        return mockMvc.perform(delete(path).header("Authorization", "Bearer $token"))
    }

    @Test
    fun `deleting a patient also deletes its schedules and reports`() {
        val report = report(doctor, patient)

        deleteAsAdmin("/patients/${patient.id}").andExpect(status().isNoContent)

        assertThat(patientRepository.existsById(patient.id)).isFalse
        assertThat(scheduleRepository.existsById(doctorSchedule.id)).isFalse
        assertThat(reportRepository.existsById(report.id)).isFalse
        assertThat(appUserRepository.existsById(doctor.id)).isTrue
        assertThat(scheduleRepository.existsById(otherSchedule.id)).isTrue
    }

    @Test
    fun `deleting a user also deletes their schedules, assignments, notifications, tokens and announcements`() {
        val notification = notification(doctor)
        val otherNotification = notification(otherDoctor)
        val announcement = announcement(doctor)
        val resetToken = passwordResetTokenRepository.save(
            PasswordResetToken(doctor, UUID.randomUUID().toString(), LocalDateTime.now().plusHours(1))
        )

        deleteAsAdmin("/users/${doctor.id}").andExpect(status().isNoContent)

        assertThat(appUserRepository.existsById(doctor.id)).isFalse
        assertThat(scheduleRepository.existsById(doctorSchedule.id)).isFalse
        assertThat(notificationRepository.existsById(notification.id)).isFalse
        assertThat(announcementRepository.existsById(announcement.id)).isFalse
        assertThat(passwordResetTokenRepository.existsById(resetToken.id)).isFalse
        assertThat(doctorIdsOf(patient)).containsExactly(otherDoctor.id)
        assertThat(scheduleRepository.existsById(otherSchedule.id)).isTrue
        assertThat(notificationRepository.existsById(otherNotification.id)).isTrue
    }

    @Test
    fun `a user with reports cannot be deleted and keeps all their data`() {
        val report = report(doctor, patient)
        val notification = notification(doctor)

        deleteAsAdmin("/users/${doctor.id}")
            .andExpect(status().isConflict)
            .andExpect(
                jsonPath("$.error").value(
                    "No se puede eliminar este usuario porque tiene informes, que son parte de la historia de los pacientes."
                )
            )

        assertThat(appUserRepository.existsById(doctor.id)).isTrue
        assertThat(reportRepository.existsById(report.id)).isTrue
        assertThat(scheduleRepository.existsById(doctorSchedule.id)).isTrue
        assertThat(notificationRepository.existsById(notification.id)).isTrue
        assertThat(doctorIdsOf(patient)).containsExactlyInAnyOrder(doctor.id, otherDoctor.id)
    }

    @Test
    fun `a specialty with reports cannot be deleted and stays on its users and announcements`() {
        report(doctor, patient)
        val announcement = announcement(doctor)

        deleteAsAdmin("/specialties/${specialty.id}")
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error").value("No se puede eliminar esta especialidad porque tiene informes."))

        transactionTemplate.execute {
            assertThat(appUserRepository.findById(doctor.id).get().specialty).isEqualTo(specialty)
            assertThat(announcementRepository.findById(announcement.id).get().specialties).containsExactly(specialty)
        }
    }

    @Test
    fun `deleting a patient deletes the files of its reports`() {
        report(doctor, patient, "first-report")
        report(otherDoctor, patient, "second-report")
        report(otherDoctor, otherPatient, "other-patient-report")

        deleteAsAdmin("/patients/${patient.id}").andExpect(status().isNoContent)

        verify(cloudinaryService, timeout(2000)).deleteByUrl("first-report")
        verify(cloudinaryService, timeout(2000)).deleteByUrl("second-report")
        verify(cloudinaryService, never()).deleteByUrl("other-patient-report")
    }

    @Test
    fun `deleting a user deletes the images and files of their announcements`() {
        announcement(doctor)
        announcement(otherDoctor)

        deleteAsAdmin("/users/${doctor.id}").andExpect(status().isNoContent)

        verify(cloudinaryService, timeout(2000)).deleteByUrl("image-of-${doctor.id}")
        verify(cloudinaryService, timeout(2000)).deleteByUrl("file-of-${doctor.id}")
        verify(cloudinaryService, never()).deleteByUrl("image-of-${otherDoctor.id}")
    }

    @Test
    fun `files are kept when the delete is rolled back`() {
        val report = report(doctor, patient)
        transactionTemplate.execute {
            entityManager.persist(
                Comment(
                    createdBy = entityManager.getReference(AppUser::class.java, doctor.id),
                    report = entityManager.getReference(Report::class.java, report.id),
                    date = LocalDateTime.now(),
                    message = "Blocks the delete"
                )
            )
        }

        deleteAsAdmin("/patients/${patient.id}").andExpect(status().isInternalServerError)

        assertThat(reportRepository.existsById(report.id)).isTrue
        assertThat(scheduleRepository.existsById(doctorSchedule.id)).isTrue
        verify(cloudinaryService, after(500).never()).deleteByUrl(anyString())
    }
}
