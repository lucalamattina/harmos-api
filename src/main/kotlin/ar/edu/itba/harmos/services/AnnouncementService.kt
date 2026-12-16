package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.EditAnnouncementRequest
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.AppUserRole
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.persistence.AnnouncementRepository
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.data.domain.Page
import java.time.LocalDateTime
import ar.edu.itba.harmos.services.NotificationService
import ar.edu.itba.harmos.services.AppUserService
import ar.edu.itba.harmos.services.EmailService
import ar.edu.itba.harmos.services.CloudinaryService
import ar.edu.itba.harmos.models.Notification
import ar.edu.itba.harmos.models.EmailTemplate
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.transaction.annotation.Transactional

@Service
class AnnouncementService(
    private val announcementRepository: AnnouncementRepository,
    private val specialtyService: SpecialtyService,
    private val asyncNotificationService: AsyncNotificationService,
    private val cloudinaryService: CloudinaryService
) {
    private val logger = LoggerFactory.getLogger(AnnouncementService::class.java)

    fun createAnnouncement(createAnnouncementRequest: CreateAnnouncementRequest, createdBy: AppUser): Announcement? {
        val allSpecialties = specialtyService.getAllSpecialties()
        val specialties = emptyIfEverySpecialty(
            createAnnouncementRequest.specialties.mapNotNull { specialtyService.getSpecialtyByName(it) },
            allSpecialties
        )

        val announcement = Announcement(
            createAnnouncementRequest.title,
            createAnnouncementRequest.content,
            LocalDateTime.now(),
            specialties.toMutableSet(),
            createdBy
        )
        val savedAnnouncement = announcementRepository.save(announcement)

        asyncNotificationService.processAnnouncementNotificationsAsync(
            savedAnnouncement, 
            specialties.ifEmpty { allSpecialties },
            createdBy
        )

        return savedAnnouncement
    }

    // An announcement for everyone is stored without specialties, so it also reaches the ones created later.
    private fun emptyIfEverySpecialty(chosen: List<Specialty>, all: List<Specialty>): List<Specialty> =
        if (chosen.containsAll(all)) emptyList() else chosen

    @Transactional
    fun clearSpecialtiesOfGeneralAnnouncements(): List<Long> {
        val announcements = announcementRepository.findListingEverySpecialty()
        announcements.forEach { it.specialties.clear() }
        announcementRepository.saveAll(announcements)
        return announcements.map { it.id }
    }

    fun searchAnnouncementsByPage(page: Int, offset: Int, specialties: List<String>?): Page<Announcement> {
        val pageable = PageRequest.of(page, offset, Sort.by(Sort.Direction.DESC, "date"))
        return if (specialties == null) {
            announcementRepository.findAll(pageable)
        } else {
            announcementRepository.findBySpecialtiesIn(specialties, pageable)
        }
    }

    fun searchAnnouncementsVisibleTo(appUser: AppUser, page: Int, offset: Int, specialties: List<String>?): Page<Announcement> {
        if (isAdmin(appUser)) {
            return searchAnnouncementsByPage(page, offset, specialties)
        }
        val pageable = PageRequest.of(page, offset, Sort.by(Sort.Direction.DESC, "date"))
        val specialtyName = appUser.specialty?.name
            ?: return announcementRepository.findForAllSpecialties(pageable)
        return announcementRepository.findVisibleToSpecialty(specialtyName, pageable)
    }

    fun canView(appUser: AppUser, announcement: Announcement): Boolean {
        if (isAdmin(appUser)) return true
        val specialtyId = appUser.specialty?.id
        if (specialtyId != null && announcement.specialties.any { it.id == specialtyId }) return true
        return announcement.specialties.isEmpty() || announcement.specialties.containsAll(specialtyService.getAllSpecialties())
    }

    private fun isAdmin(appUser: AppUser) = appUser.roles.any { it.role == AppUserRole.ADMINISTRATOR.roleName }

    fun searchAnnouncementsByCreatedByAndPage(createdBy: AppUser, page: Int, offset: Int): List<Announcement> {
        val pageable = PageRequest.of(page, offset, Sort.by(Sort.Direction.DESC, "date"))
        val announcementsPage = announcementRepository.findByCreatedBy(createdBy, pageable)
        return announcementsPage.content
    }

    fun getAnnouncementById(id: Long): Announcement? {
        val opt = announcementRepository.findById(id)
        if (opt.isPresent) {
            return opt.get()
        }
        return null
    }

    fun updateAnnouncement(id: Long, editRequest: EditAnnouncementRequest): Announcement {
        val existingAnnouncement = announcementRepository.findById(id)
            .orElseThrow { RuntimeException("Announcement not found with id $id") }

        editRequest.title?.let { existingAnnouncement.title = it }
        editRequest.content?.let { existingAnnouncement.content = it }
        editRequest.specialties?.let { names ->
            val specialties = names.mapNotNull { specialtyService.getSpecialtyByName(it) }
            if (names.isEmpty() || specialties.isNotEmpty()) {
                existingAnnouncement.specialties.clear()
                existingAnnouncement.specialties.addAll(
                    emptyIfEverySpecialty(specialties, specialtyService.getAllSpecialties())
                )
            }
        }
        return announcementRepository.save(existingAnnouncement)
    }

    fun deleteAnnouncement(id: Long): Boolean {
        val announcement = getAnnouncementById(id) ?: return false
        
        try {
            logger.info("Deleting announcement $id with ${announcement.images.size} images and ${announcement.files.size} files")

            announcement.images.forEach { imageUrl ->
                try {
                    logger.debug("Attempting to delete image: $imageUrl")
                    val deleted = cloudinaryService.deleteByUrl(imageUrl)
                    logger.debug("Image deletion result: $deleted")
                    if (!deleted) {
                        logger.warn("Failed to delete image from Cloudinary: $imageUrl")
                    }
                } catch (e: Exception) {
                    logger.error("Error deleting image from Cloudinary: $imageUrl", e)
                }
            }

            announcement.files.forEach { fileUrl ->
                try {
                    logger.debug("Attempting to delete file: $fileUrl")
                    val deleted = cloudinaryService.deleteByUrl(fileUrl)
                    logger.debug("File deletion result: $deleted")
                    if (!deleted) {
                        logger.warn("Failed to delete file from Cloudinary: $fileUrl")
                    }
                } catch (e: Exception) {
                    logger.error("Error deleting file from Cloudinary: $fileUrl", e)
                }
            }

            logger.debug("Deleting announcement from database")
            announcementRepository.deleteById(id)
            logger.info("Announcement $id deleted successfully")
            return true
        } catch (e: Exception) {
            logger.error("Error deleting announcement with id $id", e)
            return false
        }
    }

    fun updateAnnouncementFiles(announcement: Announcement): Announcement {
        return announcementRepository.save(announcement)
    }
}