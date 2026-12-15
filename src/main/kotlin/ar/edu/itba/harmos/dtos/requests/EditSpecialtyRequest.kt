package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.Size

data class EditSpecialtyRequest(
    @field:Size(max = 255, message = "El nombre no puede exceder 255 caracteres.")
    val name: String?,

    val data: String? = null
)
