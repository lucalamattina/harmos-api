package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.Size

data class EditAnnouncementRequest(
    @field:Size(max = 255, message = "El título no puede exceder 255 caracteres.")
    val title: String?,

    val content: String?,

    val specialties: List<String>? = null
)
