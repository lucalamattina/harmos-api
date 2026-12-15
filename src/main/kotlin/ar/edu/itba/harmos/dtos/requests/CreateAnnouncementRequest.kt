package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size

data class CreateAnnouncementRequest(
    @field:NotBlank(message = "El título es obligatorio.")
    @field:Size(max = 255, message = "El título no puede exceder 255 caracteres.")
    val title: String,

    @field:NotBlank(message = "El contenido es obligatorio.")
    val content: String,

    val specialties: List<String> = emptyList() // empty means every specialty
)
