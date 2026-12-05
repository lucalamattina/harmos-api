package ar.edu.itba.harmos.app.config

import ar.edu.itba.harmos.app.config.demo.DemoAssetUploader
import ar.edu.itba.harmos.app.config.demo.DemoData
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.AppUserRole
import ar.edu.itba.harmos.models.Notification
import ar.edu.itba.harmos.models.Patient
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
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.CommandLineRunner
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/**
 * Carga los datos de la demo (DemoData) al arrancar, solo si app.database.repopulate=true
 * (variable de entorno REPOPULATE). Borra todos los datos existentes antes de cargar.
 */
@Component
class DataInitializer(
        private val appUserRepository: AppUserRepository,
        private val roleRepository: RoleRepository,
        private val specialtyRepository: SpecialtyRepository,
        private val patientRepository: PatientRepository,
        private val scheduleRepository: ScheduleRepository,
        private val announcementRepository: AnnouncementRepository,
        private val notificationRepository: NotificationRepository,
        private val passwordResetTokenRepository: PasswordResetTokenRepository,
        private val reportRepository: ReportRepository,
        private val passwordEncoder: PasswordEncoder,
        private val assetUploader: DemoAssetUploader,
        @Value("\${app.database.repopulate:false}") private val repopulateDatabase: Boolean
) : CommandLineRunner {

    private val logger = LoggerFactory.getLogger(DataInitializer::class.java)

    // Spring calls run() through the proxy, so the whole seed is one transaction: a restart
    // mid-seed rolls back instead of leaving the database wiped or half-loaded.
    @Transactional
    override fun run(vararg args: String?) {
        if (repopulateDatabase) seed()
    }

    @Transactional
    fun seed() {
        clearDatabase()
        val now = LocalDateTime.now()

        val doctorRole = roleRepository.save(Role(role = AppUserRole.DOCTOR.roleName))
        val adminRole = roleRepository.save(Role(role = AppUserRole.ADMINISTRATOR.roleName))

        val specialties = DemoData.specialties.associateWith { specialtyRepository.save(Specialty(name = it)) }

        val users = DemoData.users.associate { u ->
            u.key to appUserRepository.save(
                AppUser(
                    email = u.email,
                    password = passwordEncoder.encode(u.password),
                    firstName = u.firstName,
                    lastName = u.lastName,
                    phone = u.phone,
                    specialty = u.specialty?.let { specialties.getValue(it) },
                    roles = mutableSetOf(if (u.admin) adminRole else doctorRole)
                )
            )
        }

        val patients = DemoData.patients.associate { p ->
            p.key to patientRepository.save(
                Patient(p.firstName, p.lastName, p.phone, p.status, p.doctorKeys.map { users.getValue(it) }.toMutableList(), emptyList())
            )
        }

        scheduleRepository.saveAll(DemoData.schedules.map { s ->
            Schedule(s.day, s.hourFrom, s.minuteFrom, s.hourTo, s.minuteTo, users.getValue(s.doctorKey), patients.getValue(s.patientKey))
        })

        val announcements = DemoData.announcements.associate { a ->
            a.key to announcementRepository.save(
                Announcement(
                    title = a.title,
                    content = a.content,
                    date = now.minusDays(a.daysAgo),
                    specialties = a.specialties.map { specialties.getValue(it) }.toMutableSet(),
                    createdBy = users.getValue(a.authorKey),
                    images = a.imageResources.mapNotNull { assetUploader.uploadImage(it, "announcements") }.toMutableList(),
                    files = a.fileResources.mapNotNull { assetUploader.uploadDocument(it, "announcements") }.toMutableList()
                )
            )
        }

        val reports = DemoData.reports.mapNotNull { r ->
            val isImage = r.fileResource.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png")
            val url = if (isImage) assetUploader.uploadImage(r.fileResource, "reports")
                      else assetUploader.uploadDocument(r.fileResource, "reports")
            if (url == null) {
                logger.error("Skipping demo report ${r.key}: its file could not be uploaded")
                null
            } else {
                r.key to reportRepository.save(
                    Report(
                        title = r.title,
                        patient = patients.getValue(r.patientKey),
                        doctor = users.getValue(r.authorKey),
                        specialty = specialties.getValue(r.specialty),
                        fileUrl = url,
                        date = now.minusDays(r.daysAgo)
                    )
                )
            }
        }.toMap()

        notificationRepository.saveAll(DemoData.notifications
            .filter { n -> n.reportKey == null || n.reportKey in reports }
            .map { n ->
                Notification(
                    message = n.message,
                    read = n.read,
                    date = now.minusDays(n.daysAgo),
                    user = users.getValue(n.userKey),
                    announcementId = n.announcementKey?.let { announcements.getValue(it).id },
                    reportId = n.reportKey?.let { reports.getValue(it).id }
                )
            })

        logger.warn(
            "Demo data loaded: ${specialties.size} specialties, ${users.size} users, ${patients.size} patients, " +
                "${DemoData.schedules.size} schedules, ${announcements.size} announcements, ${reports.size} reports, " +
                "${notificationRepository.count()} notifications"
        )
    }

    private fun clearDatabase() {
        passwordResetTokenRepository.deleteAll()
        reportRepository.deleteAll()
        notificationRepository.deleteAll()
        scheduleRepository.deleteAll()
        announcementRepository.deleteAll()
        patientRepository.deleteAll()
        appUserRepository.deleteAll()
        specialtyRepository.deleteAll()
        roleRepository.deleteAll()
        // Hibernate runs inserts before deletes at flush time; flush now so re-inserting
        // the same unique names (specialties, emails) does not collide with the old rows.
        roleRepository.flush()
    }
}
