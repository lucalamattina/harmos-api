package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateAppUserRequest
import ar.edu.itba.harmos.dtos.requests.CreatePatientRequest
import ar.edu.itba.harmos.dtos.requests.CreateSpecialtyRequest
import ar.edu.itba.harmos.dtos.requests.EditAppUserRequest
import ar.edu.itba.harmos.dtos.requests.EditSpecialtyRequest
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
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
import ar.edu.itba.harmos.testutil.Fixtures
import ar.edu.itba.harmos.testutil.mAny
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import org.springframework.security.crypto.password.PasswordEncoder
import java.util.Optional

class UserPatientSpecialtyServicesTest {
    private val kine = Fixtures.specialty(1, "Kinesiología")

    @Nested
    inner class AppUsers {
        private lateinit var users: AppUserRepository
        private lateinit var roles: RoleRepository
        private lateinit var specialtyService: SpecialtyService
        private lateinit var encoder: PasswordEncoder
        private lateinit var service: AppUserService

        private fun request(specialty: String? = null, roles: List<String>? = emptyList()) =
            CreateAppUserRequest("nuevo@harmos.com", "password123", "Nue", "Vo", "11", specialty, roles)

        @BeforeEach
        fun setUp() {
            users = mock(AppUserRepository::class.java)
            roles = mock(RoleRepository::class.java)
            specialtyService = mock(SpecialtyService::class.java)
            encoder = mock(PasswordEncoder::class.java)
            service = AppUserService(
                users, roles, encoder, specialtyService,
                mock(PasswordResetTokenRepository::class.java), mock(EmailService::class.java),
                mock(ReportRepository::class.java), mock(ScheduleRepository::class.java),
                mock(PatientRepository::class.java), mock(NotificationRepository::class.java),
                mock(ApplicationEventPublisher::class.java), "http://front"
            )
            `when`(users.save(mAny<AppUser>())).thenAnswer { it.arguments[0] }
            `when`(encoder.encode(anyString())).thenAnswer { "enc(" + it.arguments[0] + ")" }
            `when`(roles.findByRole("DOCTOR")).thenReturn(Fixtures.doctorRole)
            `when`(roles.findByRole("ADMINISTRATOR")).thenReturn(Fixtures.adminRole)
        }

        @Test
        fun `createUser rejects a duplicate email`() {
            `when`(users.findByEmail("nuevo@harmos.com")).thenReturn(Fixtures.doctor())

            assertThatThrownBy { service.createUser(request()) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("email")
            verify(users, never()).save(mAny<AppUser>())
        }

        @Test
        fun `createUser rejects an unknown specialty`() {
            assertThatThrownBy { service.createUser(request(specialty = "Magia")) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("Magia")
        }

        @Test
        fun `createUser without valid roles assigns DOCTOR and hashes the password`() {
            val user = service.createUser(request(roles = listOf("SUPERUSER")))

            assertThat(user.roles).containsExactly(Fixtures.doctorRole)
            assertThat(user.password).isEqualTo("enc(password123)")
            assertThat(user.specialty).isNull()
        }

        @Test
        fun `createUser with null roles also assigns DOCTOR`() {
            assertThat(service.createUser(request(roles = null)).roles).containsExactly(Fixtures.doctorRole)
        }

        @Test
        fun `createUser keeps the admin role case-insensitively and the specialty`() {
            `when`(specialtyService.getSpecialtyByName("Kinesiología")).thenReturn(kine)

            val user = service.createUser(request(specialty = "Kinesiología", roles = listOf("administrator")))

            assertThat(user.roles).containsExactly(Fixtures.adminRole)
            assertThat(user.specialty).isEqualTo(kine)
        }

        @Test
        fun `getAppUserById and getAppUserByEmail`() {
            val doc = Fixtures.doctor(10)
            `when`(users.findById(10L)).thenReturn(Optional.of(doc))
            `when`(users.findById(11L)).thenReturn(Optional.empty())
            `when`(users.findByEmail("a@b")).thenReturn(doc)

            assertThat(service.getAppUserById(10L)).isEqualTo(doc)
            assertThat(service.getAppUserById(11L)).isNull()
            assertThat(service.getAppUserByEmail("a@b")).isEqualTo(doc)
        }

        @Test
        fun `deleteUserById deletes existing users only`() {
            val doc = Fixtures.doctor(10)
            `when`(users.findById(10L)).thenReturn(Optional.of(doc))
            `when`(users.findById(11L)).thenReturn(Optional.empty())

            assertThat(service.deleteUserById(10L)).isTrue
            verify(users).delete(doc)
            assertThat(service.deleteUserById(11L)).isFalse
        }

        @Test
        fun `addSpecialtyToUser validates user and specialty`() {
            val doc = Fixtures.doctor(10)
            `when`(users.findById(10L)).thenReturn(Optional.of(doc))
            `when`(users.findById(11L)).thenReturn(Optional.empty())
            `when`(specialtyService.getSpecialtyById(1L)).thenReturn(kine)

            assertThat(service.addSpecialtyToUser(11L, 1L)).isFalse
            assertThat(service.addSpecialtyToUser(10L, 99L)).isFalse
            assertThat(service.addSpecialtyToUser(10L, 1L)).isTrue
            assertThat(doc.specialty).isEqualTo(kine)
        }

        @Test
        fun `updateUser returns null when missing`() {
            `when`(users.findById(10L)).thenReturn(Optional.empty())
            assertThat(service.updateUser(10L, EditAppUserRequest("a", null, null))).isNull()
        }

        @Test
        fun `updateUser trims fields and changes specialty and roles`() {
            val doc = Fixtures.doctor(10)
            `when`(users.findById(10L)).thenReturn(Optional.of(doc))
            `when`(specialtyService.getSpecialtyByName("Kinesiología")).thenReturn(kine)

            val updated = service.updateUser(
                10L, EditAppUserRequest(" Ana ", " Paz ", " 123 ", " Kinesiología ", listOf(" ADMINISTRATOR ", "nada"))
            )!!

            assertThat(updated.firstName).isEqualTo("Ana")
            assertThat(updated.lastName).isEqualTo("Paz")
            assertThat(updated.phone).isEqualTo("123")
            assertThat(updated.specialty).isEqualTo(kine)
            assertThat(updated.roles).containsExactly(Fixtures.adminRole)
        }

        @Test
        fun `updateUser with a blank specialty clears it and invalid roles change nothing`() {
            val doc = Fixtures.doctor(10, specialty = kine)
            `when`(users.findById(10L)).thenReturn(Optional.of(doc))

            val updated = service.updateUser(10L, EditAppUserRequest(null, null, null, "  ", listOf("ROOT")))!!

            assertThat(updated.specialty).isNull()
            assertThat(updated.roles).containsExactly(Fixtures.doctorRole)
        }
    }

    @Nested
    inner class Patients {
        private lateinit var patients: PatientRepository
        private lateinit var users: AppUserRepository
        private lateinit var service: PatientService

        @BeforeEach
        fun setUp() {
            patients = mock(PatientRepository::class.java)
            users = mock(AppUserRepository::class.java)
            service = PatientService(
                patients, users, mock(ScheduleRepository::class.java),
                mock(ReportRepository::class.java), mock(ApplicationEventPublisher::class.java)
            )
            `when`(patients.save(mAny<Patient>())).thenAnswer { it.arguments[0] }
        }

        @Test
        fun `createPatient with doctors looks them up by id`() {
            val doc = Fixtures.doctor(10)
            `when`(users.findAllById(listOf(10L))).thenReturn(listOf(doc))

            val p = service.createPatient(CreatePatientRequest("Juan", "Pérez", "11", PatientStatus.ACTIVE, listOf(10L)))

            assertThat(p.doctors).containsExactly(doc)
            assertThat(p.status).isEqualTo(PatientStatus.ACTIVE)
        }

        @Test
        fun `createPatient without doctors leaves it unassigned`() {
            val p = service.createPatient(CreatePatientRequest("Juan", "Pérez", "11"))
            assertThat(p.doctors).isEmpty()
            assertThat(p.status).isEqualTo(PatientStatus.PENDING)
        }

        @Test
        fun `getPatientById and deletePatientById`() {
            val p = Fixtures.patient(100)
            `when`(patients.findById(100L)).thenReturn(Optional.of(p))
            `when`(patients.findById(101L)).thenReturn(Optional.empty())

            assertThat(service.getPatientById(100L)).isEqualTo(p)
            assertThat(service.getPatientById(101L)).isNull()
            assertThat(service.deletePatientById(100L)).isTrue
            verify(patients).delete(p)
            assertThat(service.deletePatientById(101L)).isFalse
        }

        @Test
        fun `removeDoctorFromPatient returns false when the doctor does not exist`() {
            `when`(patients.existsById(100L)).thenReturn(true)
            `when`(users.existsById(10L)).thenReturn(false)

            assertThat(service.removeDoctorFromPatient(100L, 10L)).isFalse
            verify(patients, never()).removeDoctorFromPatient(100L, 10L)
        }
    }

    @Nested
    inner class Specialties {
        private lateinit var repo: SpecialtyRepository
        private lateinit var service: SpecialtyService

        @BeforeEach
        fun setUp() {
            repo = mock(SpecialtyRepository::class.java)
            service = SpecialtyService(
                repo, mock(AppUserRepository::class.java), mock(AnnouncementRepository::class.java), mock(ReportRepository::class.java)
            )
            `when`(repo.save(mAny<Specialty>())).thenAnswer { it.arguments[0] }
        }

        @Test
        fun `createSpecialty returns null when the name already exists`() {
            `when`(repo.findByName("Kinesiología")).thenReturn(kine)
            assertThat(service.createSpecialty(CreateSpecialtyRequest("Kinesiología"))).isNull()
            verify(repo, never()).save(mAny<Specialty>())
        }

        @Test
        fun `createSpecialty saves a new one`() {
            assertThat(service.createSpecialty(CreateSpecialtyRequest("Nueva"))!!.name).isEqualTo("Nueva")
        }

        @Test
        fun `getSpecialtyById and getAllSpecialties`() {
            `when`(repo.findById(1L)).thenReturn(Optional.of(kine))
            `when`(repo.findById(2L)).thenReturn(Optional.empty())
            `when`(repo.findAll()).thenReturn(listOf(kine))

            assertThat(service.getSpecialtyById(1L)).isEqualTo(kine)
            assertThat(service.getSpecialtyById(2L)).isNull()
            assertThat(service.getAllSpecialties()).containsExactly(kine)
        }

        @Test
        fun `updateSpecialty returns null when missing`() {
            `when`(repo.findById(1L)).thenReturn(Optional.empty())
            assertThat(service.updateSpecialty(1L, EditSpecialtyRequest("x"))).isNull()
        }

        @Test
        fun `updateSpecialty renames keeping the id`() {
            `when`(repo.findById(1L)).thenReturn(Optional.of(kine))

            val updated = service.updateSpecialty(1L, EditSpecialtyRequest("Kinesiología Deportiva"))!!

            assertThat(updated.id).isEqualTo(1L)
            assertThat(updated.name).isEqualTo("Kinesiología Deportiva")
        }

        @Test
        fun `updateSpecialty without a name or with the same name skips the duplicate check`() {
            `when`(repo.findById(1L)).thenReturn(Optional.of(kine))

            assertThat(service.updateSpecialty(1L, EditSpecialtyRequest(null))!!.name).isEqualTo("Kinesiología")
            assertThat(service.updateSpecialty(1L, EditSpecialtyRequest("Kinesiología"))!!.name).isEqualTo("Kinesiología")
            verify(repo, never()).findByName(anyString())
        }

        @Test
        fun `updateSpecialty rejects a name used by another specialty`() {
            `when`(repo.findById(1L)).thenReturn(Optional.of(kine))
            `when`(repo.findByName("Fono")).thenReturn(Fixtures.specialty(2, "Fono"))

            assertThatThrownBy { service.updateSpecialty(1L, EditSpecialtyRequest("Fono")) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessage("Ya existe una especialidad con ese nombre.")
        }
    }
}
