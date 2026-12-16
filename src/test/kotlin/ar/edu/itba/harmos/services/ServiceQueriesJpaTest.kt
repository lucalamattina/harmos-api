package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.CreateScheduleRequest
import ar.edu.itba.harmos.dtos.requests.EditAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.EditAppUserRequest
import ar.edu.itba.harmos.exceptions.InvalidScheduleException
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.models.Role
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
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.context.ApplicationEventPublisher
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.DayOfWeek
import java.time.LocalDateTime

@DataJpaTest
class ServiceQueriesJpaTest {
    @MockBean private lateinit var javaMailSender: JavaMailSender

    @Autowired private lateinit var em: TestEntityManager
    @Autowired private lateinit var reportRepository: ReportRepository
    @Autowired private lateinit var patientRepository: PatientRepository
    @Autowired private lateinit var appUserRepository: AppUserRepository
    @Autowired private lateinit var specialtyRepository: SpecialtyRepository
    @Autowired private lateinit var announcementRepository: AnnouncementRepository
    @Autowired private lateinit var roleRepository: RoleRepository
    @Autowired private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository
    @Autowired private lateinit var scheduleRepository: ScheduleRepository
    @Autowired private lateinit var notificationRepository: NotificationRepository

    private lateinit var reportService: ReportService
    private lateinit var patientService: PatientService
    private lateinit var specialtyService: SpecialtyService
    private lateinit var appUserService: AppUserService

    private lateinit var kine: Specialty
    private lateinit var fono: Specialty
    private lateinit var doctorRole: Role
    private lateinit var ana: AppUser
    private lateinit var bruno: AppUser
    private lateinit var carla: AppUser
    private lateinit var juan: Patient
    private lateinit var maria: Patient
    private lateinit var r1: Report
    private lateinit var r2: Report
    private lateinit var r3: Report

    @BeforeEach
    fun setUp() {
        specialtyService = SpecialtyService(specialtyRepository, appUserRepository, announcementRepository, reportRepository)
        patientService = PatientService(
            patientRepository, appUserRepository, scheduleRepository, reportRepository, mock(ApplicationEventPublisher::class.java)
        )
        reportService = ReportService(
            reportRepository, patientService, specialtyService,
            mock(CloudinaryService::class.java), mock(NotificationService::class.java), mock(AsyncNotificationService::class.java)
        )
        appUserService = AppUserService(
            appUserRepository, roleRepository, BCryptPasswordEncoder(), specialtyService,
            passwordResetTokenRepository, mock(EmailService::class.java),
            reportRepository, scheduleRepository, patientRepository, notificationRepository,
            mock(ApplicationEventPublisher::class.java), "http://front"
        )

        kine = em.persist(Specialty("Kinesiología Test"))
        fono = em.persist(Specialty("Fonoaudiología Test"))
        doctorRole = em.persist(Role("DOCTOR_TEST"))
        ana = em.persist(AppUser("ana@t.com", "x", "Ana", "Gómez", "1", kine, mutableSetOf(doctorRole)))
        bruno = em.persist(AppUser("bruno@t.com", "x", "Bruno", "Díaz", "2", fono, mutableSetOf(doctorRole)))
        carla = em.persist(AppUser("carla@t.com", "x", "Carla", "Ruiz", "3", kine, mutableSetOf(doctorRole)))
        juan = em.persist(Patient("Juan", "Pérez", "9", PatientStatus.ACTIVE, mutableListOf(ana, bruno), emptyList()))
        maria = em.persist(Patient("María", "López", "8", PatientStatus.PENDING, mutableListOf(carla), emptyList()))

        r1 = em.persist(Report("Evaluación inicial", juan, ana, kine, "u1", LocalDateTime.of(2026, 1, 1, 0, 0)))
        r2 = em.persist(Report("control de evolución", juan, bruno, fono, "u2", LocalDateTime.of(2026, 2, 1, 0, 0)))
        r3 = em.persist(Report("Alta", maria, carla, kine, "u3", LocalDateTime.of(2026, 3, 1, 0, 0)))
        em.flush()
        em.clear()
    }

    @Test
    fun `admin without filters sees every report sorted by date desc`() {
        val page = reportService.getAllReportsPaginated(size = 50)
        val ids = page.content.map { it.id }
        assertThat(ids).containsSubsequence(r3.id, r2.id, r1.id)
    }

    @Test
    fun `filters by case-insensitive title, patient, specialty and doctor`() {
        assertThat(reportService.getAllReportsPaginated(title = "  EVOLUCIÓN ").content.map { it.id }).containsExactly(r2.id)
        assertThat(reportService.getAllReportsPaginated(patientId = juan.id).content.map { it.id }).containsExactlyInAnyOrder(r1.id, r2.id)
        assertThat(reportService.getAllReportsPaginated(specialtyId = kine.id).content.map { it.id }).containsExactlyInAnyOrder(r1.id, r3.id)
        assertThat(reportService.getAllReportsPaginated(doctorId = carla.id).content.map { it.id }).containsExactly(r3.id)
        assertThat(
            reportService.getAllReportsPaginated(patientId = juan.id, specialtyId = kine.id, doctorId = ana.id).content.map { it.id }
        ).containsExactly(r1.id)
    }

    @Test
    fun `sorting by title ignores case`() {
        val titles = reportService.getAllReportsPaginated(patientId = juan.id, sortBy = "title", sortDirection = "ASC").content.map { it.title }
        assertThat(titles).containsExactly("control de evolución", "Evaluación inicial")
    }

    @Test
    fun `doctor sees reports of their patients even when written by someone else`() {
        val forAna = reportService.getReportsForDoctorPaginated(ana, size = 50).content.map { it.id }
        assertThat(forAna).containsExactlyInAnyOrder(r1.id, r2.id)
    }

    @Test
    fun `doctor does not see reports of patients they are not assigned to`() {
        val forCarla = reportService.getReportsForDoctorPaginated(carla, size = 50).content.map { it.id }
        assertThat(forCarla).containsExactly(r3.id)
        assertThat(reportService.getReportsForDoctorPaginated(carla, patientId = juan.id).content).isEmpty()
    }

    @Test
    fun `doctor scope combines with the filters`() {
        val page = reportService.getReportsForDoctorPaginated(
            bruno, patientId = juan.id, specialtyId = fono.id, doctorId = bruno.id, title = "control"
        )
        assertThat(page.content.map { it.id }).containsExactly(r2.id)
    }

    private fun patients(name: String? = null, doctor: String? = null, specialty: String? = null, status: PatientStatus? = null, doctorId: Long? = null) =
        patientService.getPatients(name, doctor, specialty, status, doctorId, PageRequest.of(0, 50)).content
            .map { it.id }.filter { it == juan.id || it == maria.id }

    @Test
    fun `getPatients filters by a multi-part name`() {
        assertThat(patients(name = "juan pér")).containsExactly(juan.id)
        assertThat(patients(name = "LÓPEZ")).containsExactly(maria.id)
        assertThat(patients(name = "juan lópez")).isEmpty()
        assertThat(patients(name = "   ")).containsExactlyInAnyOrder(juan.id, maria.id)
    }

    @Test
    fun `getPatients filters by doctor name without duplicating patients`() {
        assertThat(patients(doctor = "ana gómez")).containsExactly(juan.id)
        assertThat(patients(doctor = "a")).containsExactlyInAnyOrder(juan.id, maria.id)
    }

    @Test
    fun `getPatients filters by doctor specialty, doctorId and status`() {
        assertThat(patients(specialty = fono.name)).containsExactly(juan.id)
        assertThat(patients(specialty = kine.name)).containsExactlyInAnyOrder(juan.id, maria.id)
        assertThat(patients(doctorId = carla.id)).containsExactly(maria.id)
        assertThat(patients(status = PatientStatus.PENDING)).containsExactly(maria.id)
        assertThat(patients(status = PatientStatus.ACTIVE, doctorId = carla.id)).isEmpty()
    }

    private fun users(email: String? = null, name: String? = null, specialties: List<String>? = null) =
        appUserService.findAppUsersByEmailAndSpecialties(email, name, specialties, 0, 50).content
            .map { it.email }.filter { it.endsWith("@t.com") }

    @Test
    fun `searches users by email, name and specialties`() {
        assertThat(users(email = "BRUNO")).containsExactly("bruno@t.com")
        assertThat(users(name = "carla ruiz")).containsExactly("carla@t.com")
        assertThat(users(specialties = listOf(kine.name))).containsExactlyInAnyOrder("ana@t.com", "carla@t.com")
        assertThat(users(specialties = emptyList())).hasSize(3)
        assertThat(users()).containsExactly("bruno@t.com", "ana@t.com", "carla@t.com")
    }

    @Test
    fun `searches ignore accents in the term and in the stored text`() {
        assertThat(patients(name = "maria lopez")).containsExactly(maria.id)
        assertThat(patients(name = "MARIA LOPEZ")).containsExactly(maria.id)
        assertThat(patients(name = "júan perez")).containsExactly(juan.id)
        assertThat(patients(doctor = "gomez")).containsExactly(juan.id)
        assertThat(users(name = "bruno diaz")).containsExactly("bruno@t.com")
        assertThat(users(email = "brúno@")).containsExactly("bruno@t.com")
        assertThat(reportService.getAllReportsPaginated(title = "evaluacion").content.map { it.id }).containsExactly(r1.id)
    }

    @Test
    fun `searches ignore uppercase accents, enie, dieresis and decomposed accents in the term`() {
        val others = listOf("Ángela" to "NÚÑEZ", "Lucía" to "Agüero", "Müller" to "Sosa").map { (first, last) ->
            em.persist(Patient(first, last, "7", PatientStatus.ACTIVE, mutableListOf(), emptyList()))
        }
        em.flush()
        fun search(name: String) =
            patientService.getPatients(name, null, null, null, null, PageRequest.of(0, 50)).content.map { it.id }

        assertThat(search("angela nunez")).containsExactly(others[0].id)
        assertThat(search("ángela núñez")).containsExactly(others[0].id)
        assertThat(search("aguero luci\u0301a")).containsExactly(others[1].id)
        assertThat(search("muller")).containsExactly(others[2].id)
    }

    @Test
    fun `Nunez and Núñez find each other`() {
        val ids = listOf("Nunez", "Núñez").map {
            em.persist(Patient("Pablo", it, "7", PatientStatus.ACTIVE, mutableListOf(), emptyList())).id
        }
        em.flush()

        listOf("Nunez", "Núñez", "nuñez").forEach { name ->
            val found = patientService.getPatients(name, null, null, null, null, PageRequest.of(0, 50)).content.map { it.id }
            assertThat(found).containsExactlyInAnyOrderElementsOf(ids)
        }
    }

    @Test
    fun `findUsersBySpecialties returns users with those specialties`() {
        val emails = appUserService.findUsersBySpecialties(listOf(fono), 0, 10).map { it.email }
        assertThat(emails).containsExactly("bruno@t.com")
    }

    @Test
    fun `only an exact duplicate of a schedule is rejected`() {
        val service = ScheduleService(scheduleRepository)
        fun create(doctor: AppUser = ana, patient: Patient = juan, day: DayOfWeek = DayOfWeek.MONDAY, hourFrom: Int = 9, hourTo: Int = 10) =
            service.createSchedule(CreateScheduleRequest(day, hourFrom, 0, hourTo, 0, null, doctor.id, patient.id), doctor, patient)

        val original = create()
        assertThatThrownBy { create() }.isInstanceOf(InvalidScheduleException::class.java)

        create(doctor = bruno)
        create(patient = maria)
        create(day = DayOfWeek.TUESDAY)
        create(hourFrom = 8)
        create(hourTo = 11)
        assertThat(scheduleRepository.findAll().toList()).hasSize(6)

        service.deleteScheduleById(original.id)
        create()
    }

    @Test
    fun `getRoleNamesByEmail initializes the roles`() {
        assertThat(appUserService.getRoleNamesByEmail("ANA@t.com")).containsExactly("DOCTOR_TEST")
        assertThat(appUserService.getRoleNamesByEmail("nadie@t.com")).isNull()
    }

    @Test
    fun `updateUser with an unknown specialty still persists the name`() {
        val result = appUserService.updateUser(ana.id, EditAppUserRequest("Anita", null, null, specialty = "No existe"))
        assertThat(result).isNull()

        em.flush()
        em.clear()
        assertThat(appUserRepository.findById(ana.id).get().firstName).isEqualTo("Anita")
    }

    @Test
    fun `deleting a specialty removes it from users and announcements`() {
        val musico = em.persist(Specialty("Musicoterapia Test"))
        val dario = em.persist(AppUser("dario@t.com", "x", "Darío", "Paz", "4", musico, mutableSetOf(doctorRole)))
        val announcement = em.persist(Announcement("A", "c", LocalDateTime.now(), mutableSetOf(musico, fono), bruno))
        em.flush()
        em.clear()

        assertThat(specialtyService.deletePatientById(musico.id)).isTrue
        em.flush()
        em.clear()

        assertThat(specialtyRepository.findById(musico.id)).isEmpty
        assertThat(appUserRepository.findById(dario.id).get().specialty).isNull()
        assertThat(appUserRepository.findById(bruno.id).get().specialty!!.id).isEqualTo(fono.id)
        assertThat(announcementRepository.findById(announcement.id).get().specialties.map { it.name })
            .containsExactly(fono.name)
        assertThat(specialtyService.deletePatientById(musico.id)).isFalse
    }

    @Test
    fun `deleting a specialty with reports is rejected before changing anything`() {
        assertThatThrownBy { specialtyService.deletePatientById(kine.id) }
            .isInstanceOf(DataIntegrityViolationException::class.java)
        em.flush()
        em.clear()

        assertThat(specialtyRepository.findById(kine.id)).isPresent
        assertThat(appUserRepository.findById(ana.id).get().specialty!!.id).isEqualTo(kine.id)
    }

    @Test
    fun `findBySpecialtiesIn returns announcements with any of the specialties`() {
        val a1 = em.persist(Announcement("A1", "c", LocalDateTime.now(), mutableSetOf(kine), ana))
        val a2 = em.persist(Announcement("A2", "c", LocalDateTime.now(), mutableSetOf(fono, kine), bruno))
        em.flush()

        val page = announcementRepository.findBySpecialtiesIn(listOf(fono.name), PageRequest.of(0, 10, Sort.by("date")))
        assertThat(page.content.map { it.id }).containsExactly(a2.id).doesNotContain(a1.id)
    }

    @Test
    fun `findVisibleToSpecialty returns targeted and general announcements, including those without specialties`() {
        val all = specialtyRepository.findAll().toMutableSet()
        val forKine = em.persist(Announcement("Kine", "c", LocalDateTime.now(), mutableSetOf(kine), ana))
        val forFono = em.persist(Announcement("Fono", "c", LocalDateTime.now(), mutableSetOf(fono), bruno))
        val general = em.persist(Announcement("Todos", "c", LocalDateTime.now(), all, ana))
        val withoutSpecialties = em.persist(Announcement("Sin especialidades", "c", LocalDateTime.now(), mutableSetOf(), ana))
        em.flush()

        val kinePage = announcementRepository.findVisibleToSpecialty(kine.name, PageRequest.of(0, 10))
        assertThat(kinePage.content.map { it.id }).containsExactlyInAnyOrder(forKine.id, general.id, withoutSpecialties.id)

        val generalPage = announcementRepository.findForAllSpecialties(PageRequest.of(0, 10))
        assertThat(generalPage.content.map { it.id }).containsExactlyInAnyOrder(general.id, withoutSpecialties.id).doesNotContain(forFono.id)
    }

    private fun announcementService() = AnnouncementService(
        announcementRepository, specialtyService, mock(AsyncNotificationService::class.java), mock(CloudinaryService::class.java)
    )

    private fun visibleTo(user: AppUser) = announcementService().searchAnnouncementsVisibleTo(user, 0, 50, null).content
        .map { it.title }.also { listed ->
            val readable = announcementRepository.findAll().filter { announcementService().canView(user, it) }.map { it.title }
            assertThat(listed).containsExactlyInAnyOrderElementsOf(readable)
        }

    private fun specialtyCreatedLater(): AppUser {
        val musico = em.persist(Specialty("Musicoterapia Test"))
        val dario = em.persist(AppUser("dario@t.com", "x", "Darío", "Paz", "4", musico, mutableSetOf(doctorRole)))
        em.flush()
        return dario
    }

    @Test
    fun `an announcement for everyone reaches specialties created later and users without one`() {
        val admin = em.persist(AppUser("adm@t.com", "x", "Ad", "Min", "5", null, mutableSetOf(em.persist(Role("ADMINISTRATOR")))))
        val withoutSpecialty = em.persist(AppUser("sin@t.com", "x", "Sin", "Esp", "6", null, mutableSetOf(doctorRole)))
        val service = announcementService()
        service.createAnnouncement(CreateAnnouncementRequest("Todos", "c"), ana)
        service.createAnnouncement(CreateAnnouncementRequest("Kine", "c", listOf(kine.name)), ana)
        val edited = service.createAnnouncement(CreateAnnouncementRequest("Editado", "c", listOf(kine.name)), ana)!!
        service.updateAnnouncement(edited.id, EditAnnouncementRequest(null, null, emptyList()))
        em.flush()
        val dario = specialtyCreatedLater()
        em.clear()

        assertThat(visibleTo(dario)).containsExactlyInAnyOrder("Todos", "Editado")
        assertThat(visibleTo(withoutSpecialty)).containsExactlyInAnyOrder("Todos", "Editado")
        assertThat(visibleTo(bruno)).containsExactlyInAnyOrder("Todos", "Editado")
        assertThat(visibleTo(ana)).containsExactlyInAnyOrder("Todos", "Editado", "Kine")
        assertThat(visibleTo(admin)).containsExactlyInAnyOrder("Todos", "Editado", "Kine")
    }

    @Test
    fun `existing announcements for everyone also reach specialties created later`() {
        val all = specialtyRepository.findAll().toMutableSet()
        val general = em.persist(Announcement("Viejo para todos", "c", LocalDateTime.now(), all, ana))
        em.persist(Announcement("Viejo para kine", "c", LocalDateTime.now(), mutableSetOf(kine), ana))
        em.persist(Announcement("Sin especialidades", "c", LocalDateTime.now(), mutableSetOf(), ana))
        em.flush()
        em.clear()

        assertThat(announcementService().clearSpecialtiesOfGeneralAnnouncements()).containsExactly(general.id)
        em.flush()
        em.clear()
        assertThat(announcementService().clearSpecialtiesOfGeneralAnnouncements()).isEmpty()

        val dario = specialtyCreatedLater()
        assertThat(visibleTo(dario)).containsExactlyInAnyOrder("Viejo para todos", "Sin especialidades")
        assertThat(visibleTo(ana)).containsExactlyInAnyOrder("Viejo para todos", "Viejo para kine", "Sin especialidades")
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun `an announcement notifies and emails everyone who can see it, except its author`() {
        em.persist(AppUser("sin@t.com", "x", "Sin", "Esp", "6", null, mutableSetOf(doctorRole)))
        specialtyCreatedLater()
        val emailService = mock(EmailService::class.java)
        val service = AnnouncementService(
            announcementRepository, specialtyService,
            AsyncNotificationService(NotificationService(notificationRepository), appUserService, emailService, "http://front"),
            mock(CloudinaryService::class.java)
        )
        fun notified(id: Long) = notificationRepository.findAll().filter { it.announcementId == id }.map { it.user.email }
        fun emailed() = mockingDetails(emailService).invocations.flatMap { it.arguments[0] as List<String> }

        val everyone = appUserRepository.findAll().map { it.email } - ana.email
        val general = service.createAnnouncement(CreateAnnouncementRequest("Todos", "c"), ana)!!
        assertThat(everyone).contains("sin@t.com", "dario@t.com", "bruno@t.com")
        assertThat(notified(general.id)).containsExactlyInAnyOrderElementsOf(everyone)
        assertThat(emailed()).containsExactlyInAnyOrderElementsOf(everyone)

        val targeted = service.createAnnouncement(CreateAnnouncementRequest("Kine", "c", listOf(kine.name)), ana)!!
        assertThat(notified(targeted.id)).containsExactly("carla@t.com")
        assertThat(emailed() - everyone.toSet()).isEmpty()
        assertThat(emailed()).hasSize(everyone.size + 1)

        // Neither editing nor converting the existing announcements sends anything.
        service.updateAnnouncement(targeted.id, EditAnnouncementRequest(null, null, emptyList()))
        service.updateAnnouncement(general.id, EditAnnouncementRequest(null, null, listOf(kine.name)))
        em.persist(Announcement("Viejo", "c", LocalDateTime.now(), specialtyRepository.findAll().toMutableSet(), ana))
        em.flush()
        assertThat(service.clearSpecialtiesOfGeneralAnnouncements()).hasSize(1)
        assertThat(notificationRepository.findAll().toList()).hasSize(everyone.size + 1)
        assertThat(emailed()).hasSize(everyone.size + 1)
    }

    @Test
    fun `filtering by specialty includes the announcements for everyone`() {
        em.persist(Announcement("Todos", "c", LocalDateTime.now(), mutableSetOf(), ana))
        em.persist(Announcement("Kine", "c", LocalDateTime.now(), mutableSetOf(kine), ana))
        em.persist(Announcement("Fono", "c", LocalDateTime.now(), mutableSetOf(fono), ana))
        em.flush()

        val titles = announcementRepository.findBySpecialtiesIn(listOf(kine.name), PageRequest.of(0, 10)).content.map { it.title }
        assertThat(titles).containsExactlyInAnyOrder("Todos", "Kine")
    }
}
