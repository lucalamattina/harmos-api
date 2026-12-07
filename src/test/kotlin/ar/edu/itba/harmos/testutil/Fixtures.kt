package ar.edu.itba.harmos.testutil

import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.AppUserRole
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.models.Role
import ar.edu.itba.harmos.models.Specialty
import io.jsonwebtoken.Jwts
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.time.LocalDateTime

/** Objetos de dominio armados a mano para tests unitarios. */
object Fixtures {
    val doctorRole = Role(AppUserRole.DOCTOR.roleName, 1L)
    val adminRole = Role(AppUserRole.ADMINISTRATOR.roleName, 2L)

    fun specialty(id: Long = 1L, name: String = "Kinesiología") = Specialty(name, id)

    fun doctor(id: Long = 10L, email: String = "doc$id@harmos.com", specialty: Specialty? = null) = AppUser(
        email = email, password = "hash", firstName = "Doc", lastName = "Tor$id", phone = "11",
        specialty = specialty, roles = mutableSetOf(doctorRole), id = id
    )

    fun admin(id: Long = 1L, email: String = "admin@harmos.com") = AppUser(
        email = email, password = "hash", firstName = "Ad", lastName = "Min", phone = "11",
        roles = mutableSetOf(adminRole), id = id
    )

    fun patient(id: Long = 100L, doctors: MutableList<AppUser> = mutableListOf(), status: PatientStatus = PatientStatus.PENDING) =
        Patient("Juan", "Pérez", "11", status, doctors, emptyList(), id)

    fun announcement(
        id: Long = 5L,
        createdBy: AppUser = doctor(),
        specialties: MutableSet<Specialty> = mutableSetOf(specialty()),
        images: MutableList<String> = mutableListOf(),
        files: MutableList<String> = mutableListOf()
    ) = Announcement(
        "Título", "Contenido", LocalDateTime.of(2026, 12, 1, 10, 0), specialties, createdBy,
        images, files, id = id
    )

    fun report(
        id: Long = 50L,
        doctor: AppUser = doctor(),
        patient: Patient = patient(doctors = mutableListOf(doctor)),
        specialty: Specialty = specialty(),
        fileUrl: String = "https://res.cloudinary.com/c/raw/upload/v1/harmos/reports/informe_123.pdf",
        title: String = "Evolución"
    ) = Report(title, patient, doctor, specialty, fileUrl, LocalDateTime.of(2026, 11, 20, 9, 0), id = id)

    /** Simula lo que deja AuthorizationFilter en el contexto: Claims como principal. */
    fun authenticateAs(user: AppUser) {
        val claims = Jwts.claims().setSubject(user.id.toString())
        claims["email"] = user.email
        val authorities = user.roles.map { SimpleGrantedAuthority(it.role) }
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(claims, null, authorities)
    }
}
