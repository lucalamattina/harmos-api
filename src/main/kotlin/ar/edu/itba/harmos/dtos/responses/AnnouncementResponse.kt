package ar.edu.itba.harmos.dtos.responses

import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.services.CloudinaryService
import com.fasterxml.jackson.annotation.JsonProperty
import java.time.LocalDateTime

data class AnnouncementResponse(
    val id: Long,
    val title: String,
    val content: String,
    val date: LocalDateTime,
    val createdByUserId: Long,
    val createdByName: String,
    val specialties: List<Specialty>,
    val images: List<String>,
    val files: List<FileInfo>)
{
    data class FileInfo(
        val url: String,
        @get:JsonProperty("download_url") val downloadUrl: String,
        val filename: String
    )

    companion object {
        fun singleFromModel(announcement: Announcement, cloudinaryService: CloudinaryService) : AnnouncementResponse {
            return AnnouncementResponse(
                announcement.id,
                announcement.title,
                announcement.content,
                announcement.date,
                announcement.createdBy.id,
                announcement.createdBy.name,
                announcement.specialties.toList(),
                announcement.images.map { cloudinaryService.signedDeliveryUrl(it) },
                announcement.files.map {
                    FileInfo(
                        url = cloudinaryService.expiringUrl(it),
                        downloadUrl = cloudinaryService.expiringUrl(it, attachment = true),
                        filename = cloudinaryService.extractFilenameFromUrl(it)
                    )
                }
            )
        }
        fun listFromModel(announcements: List<Announcement>, cloudinaryService: CloudinaryService): List<AnnouncementResponse> {
            return announcements.map { singleFromModel(it, cloudinaryService) }
        }
    }
}