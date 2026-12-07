package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.EditAppUserRequest
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.models.Role
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.persistence.AnnouncementRepository
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.PasswordResetTokenRepository
import ar.edu.itba.harmos.persistence.PatientRepository
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.persistence.RoleRepository
import ar.edu.itba.harmos.persistence.SpecialtyRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.LocalDateTime

/**
 * Las búsquedas con JPA Specifications solo se pueden verificar contra una base real:
 * acá corren sobre H2 con los repositorios de verdad y los services armados a mano.
 */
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

    private lateinit var reportService: ReportService
    private lateinit var patientService: PatientService
    private lateinit var specialtyService: SpecialtyService
    private lateinit var appUserService: AppUserService

    private lateinit var kine: Specialty
    private lateinit var fono: Specialty
    private lateinit var doctorRole: Role
    private lateinit var ana: AppUser      // kinesióloga
    private lateinit var bruno: AppUser    // fonoaudiólogo
    private lateinit var carla: AppUser    // kinesióloga, sin pacientes en común
    private lateinit var juan: Patient     // atendido por Ana y Bruno
    private lateinit var maria: Patient    // atendida por Carla
    private lateinit var r1: Report
    private lateinit var r2: Report
    private lateinit var r3: Report

    @BeforeEach
    fun setUp() {
        specialtyService = SpecialtyService(specialtyRepository, appUserRepository, announcementRepository)
        patientService = PatientService(patientRepository, appUserRepository)
        reportService = ReportService(
            reportRepository, patientService, specialtyService,
            mock(CloudinaryService::class.java), mock(NotificationService::class.java), mock(AsyncNotificationService::class.java)
        )
        appUserService = AppUserService(
            appUserRepository, roleRepository, BCryptPasswordEncoder(), specialtyService,
            passwordResetTokenRepository, mock(EmailService::class.java), "http://front"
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

    // ───────────────────────── reportes ─────────────────────────

    @Test
    fun `admin sin filtros ve todos los reportes ordenados por fecha desc`() {
        val page = reportService.getAllReportsPaginated(size = 50)
        val ids = page.content.map { it.id }
        assertThat(ids).containsSubsequence(r3.id, r2.id, r1.id)
    }

    @Test
    fun `filtros por titulo case insensitive paciente especialidad y doctor`() {
        assertThat(reportService.getAllReportsPaginated(title = "  EVOLUCIÓN ").content.map { it.id }).containsExactly(r2.id)
        assertThat(reportService.getAllReportsPaginated(patientId = juan.id).content.map { it.id }).containsExactlyInAnyOrder(r1.id, r2.id)
        assertThat(reportService.getAllReportsPaginated(specialtyId = kine.id).content.map { it.id }).containsExactlyInAnyOrder(r1.id, r3.id)
        assertThat(reportService.getAllReportsPaginated(doctorId = carla.id).content.map { it.id }).containsExactly(r3.id)
        assertThat(
            reportService.getAllReportsPaginated(patientId = juan.id, specialtyId = kine.id, doctorId = ana.id).content.map { it.id }
        ).containsExactly(r1.id)
    }

    @Test
    fun `orden por titulo ignora mayusculas`() {
        val titles = reportService.getAllReportsPaginated(patientId = juan.id, sortBy = "title", sortDirection = "ASC").content.map { it.title }
        // case-sensitive daría "Evaluación..." primero (E < c); ignoreCase pone "control..." antes
        assertThat(titles).containsExactly("control de evolución", "Evaluación inicial")
    }

    @Test
    fun `doctor ve los reportes de sus pacientes aunque los haya escrito otro`() {
        val forAna = reportService.getReportsForDoctorPaginated(ana, size = 50).content.map { it.id }
        assertThat(forAna).containsExactlyInAnyOrder(r1.id, r2.id)
    }

    @Test
    fun `doctor no ve reportes de pacientes que no atiende`() {
        val forCarla = reportService.getReportsForDoctorPaginated(carla, size = 50).content.map { it.id }
        assertThat(forCarla).containsExactly(r3.id)
        // aunque filtre explícitamente por un paciente ajeno
        assertThat(reportService.getReportsForDoctorPaginated(carla, patientId = juan.id).content).isEmpty()
    }

    @Test
    fun `doctor combina su alcance con los filtros`() {
        val page = reportService.getReportsForDoctorPaginated(
            bruno, patientId = juan.id, specialtyId = fono.id, doctorId = bruno.id, title = "control"
        )
        assertThat(page.content.map { it.id }).containsExactly(r2.id)
    }

    // ───────────────────────── pacientes ─────────────────────────

    private fun patients(name: String? = null, doctor: String? = null, specialty: String? = null, status: PatientStatus? = null, doctorId: Long? = null) =
        patientService.getPatients(name, doctor, specialty, status, doctorId, PageRequest.of(0, 50)).content
            .map { it.id }.filter { it == juan.id || it == maria.id }

    @Test
    fun `getPatients filtra por nombre en varias partes`() {
        assertThat(patients(name = "juan pér")).containsExactly(juan.id)
        assertThat(patients(name = "LÓPEZ")).containsExactly(maria.id)
        assertThat(patients(name = "juan lópez")).isEmpty()
        assertThat(patients(name = "   ")).containsExactlyInAnyOrder(juan.id, maria.id)
    }

    @Test
    fun `getPatients filtra por nombre de doctor sin duplicar pacientes`() {
        assertThat(patients(doctor = "ana gómez")).containsExactly(juan.id)
        // "a" matchea a Ana y a Bruno Díaz: Juan debe aparecer una sola vez
        assertThat(patients(doctor = "a")).containsExactlyInAnyOrder(juan.id, maria.id)
    }

    @Test
    fun `getPatients filtra por especialidad del doctor, doctorId y estado`() {
        assertThat(patients(specialty = fono.name)).containsExactly(juan.id)
        assertThat(patients(specialty = kine.name)).containsExactlyInAnyOrder(juan.id, maria.id)
        assertThat(patients(doctorId = carla.id)).containsExactly(maria.id)
        assertThat(patients(status = PatientStatus.PENDING)).containsExactly(maria.id)
        assertThat(patients(status = PatientStatus.ACTIVE, doctorId = carla.id)).isEmpty()
    }

    // ───────────────────────── usuarios ─────────────────────────

    private fun users(email: String? = null, name: String? = null, specialties: List<String>? = null) =
        appUserService.findAppUsersByEmailAndSpecialties(email, name, specialties, 0, 50).content
            .map { it.email }.filter { it.endsWith("@t.com") }

    @Test
    fun `buscar usuarios por email nombre y especialidades`() {
        assertThat(users(email = "BRUNO")).containsExactly("bruno@t.com")
        assertThat(users(name = "carla ruiz")).containsExactly("carla@t.com")
        assertThat(users(specialties = listOf(kine.name))).containsExactlyInAnyOrder("ana@t.com", "carla@t.com")
        assertThat(users(specialties = emptyList())).hasSize(3)
        // orden por apellido
        assertThat(users()).containsExactly("bruno@t.com", "ana@t.com", "carla@t.com")
    }

    @Test
    fun `findUsersBySpecialties devuelve los de esas especialidades`() {
        val emails = appUserService.findUsersBySpecialties(listOf(fono), 0, 10).map { it.email }
        assertThat(emails).containsExactly("bruno@t.com")
    }

    @Test
    fun `getRoleNamesByEmail inicializa los roles`() {
        assertThat(appUserService.getRoleNamesByEmail("ANA@t.com")).containsExactly("DOCTOR_TEST")
        assertThat(appUserService.getRoleNamesByEmail("nadie@t.com")).isNull()
    }

    /**
     * BUG documentado: si la especialidad pedida no existe, updateUser devuelve null
     * (el controller responde error) pero los cambios previos (nombre, teléfono) ya se
     * aplicaron sobre la entidad administrada y se persisten igual al hacer flush.
     */
    @Test
    fun `updateUser con especialidad inexistente igual persiste el nombre (bug conocido)`() {
        val result = appUserService.updateUser(ana.id, EditAppUserRequest("Anita", null, null, specialty = "No existe"))
        assertThat(result).isNull()

        em.flush()
        em.clear()
        assertThat(appUserRepository.findById(ana.id).get().firstName).isEqualTo("Anita")
    }

    // ───────────────────── especialidades y anuncios ─────────────────────

    @Test
    fun `borrar una especialidad la quita de usuarios y anuncios`() {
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

    /**
     * Una especialidad con reportes no se puede borrar (FK de reports.specialty_id).
     * El controller lo traduce a 409, pero como deletePatientById no es @Transactional,
     * en producción los usuarios y anuncios ya quedaron sin esa especialidad antes de que
     * falle el DELETE (ver reporte de bugs).
     */
    @Test
    fun `borrar una especialidad con reportes falla por integridad referencial`() {
        org.assertj.core.api.Assertions.assertThatThrownBy {
            specialtyService.deletePatientById(kine.id)
            em.flush()
        }.isInstanceOf(javax.persistence.PersistenceException::class.java)
    }

    @Test
    fun `findBySpecialtiesIn devuelve anuncios con alguna de las especialidades`() {
        val a1 = em.persist(Announcement("A1", "c", LocalDateTime.now(), mutableSetOf(kine), ana))
        val a2 = em.persist(Announcement("A2", "c", LocalDateTime.now(), mutableSetOf(fono, kine), bruno))
        em.flush()

        val page = announcementRepository.findBySpecialtiesIn(listOf(fono.name), PageRequest.of(0, 10, Sort.by("date")))
        assertThat(page.content.map { it.id }).containsExactly(a2.id).doesNotContain(a1.id)
    }
}
