package ar.edu.itba.harmos.app.config

import ar.edu.itba.harmos.services.AnnouncementService
import org.slf4j.LoggerFactory
import org.springframework.boot.CommandLineRunner
import org.springframework.stereotype.Component

/**
 * Announcements for everyone used to be stored with the specialties that existed at that moment.
 * Empties that list on startup, so they also reach the specialties created later.
 */
@Component
class GeneralAnnouncementsInitializer(
    private val announcementService: AnnouncementService
) : CommandLineRunner {
    private val logger = LoggerFactory.getLogger(GeneralAnnouncementsInitializer::class.java)

    override fun run(vararg args: String?) {
        val ids = announcementService.clearSpecialtiesOfGeneralAnnouncements()
        if (ids.isNotEmpty()) logger.warn("Announcements now stored for every specialty: $ids")
    }
}
