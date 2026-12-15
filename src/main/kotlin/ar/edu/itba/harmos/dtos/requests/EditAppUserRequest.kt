package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.Size

data class EditAppUserRequest(
    @field:Size(max = 255, message = "El nombre no puede exceder 255 caracteres.")
    val firstName: String?,

    @field:Size(max = 255, message = "El apellido no puede exceder 255 caracteres.")
    val lastName: String?,

    @field:Size(max = 50, message = "El teléfono no puede exceder 50 caracteres.")
    val phone: String?,

    val specialty: String? = null,
    val roles: List<String>? = null
)
