package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size

data class ChangePasswordRequest(
    @field:NotBlank(message = "La contraseña actual es obligatoria.")
    val currentPassword: String = "",

    @field:NotBlank(message = "La contraseña nueva es obligatoria.")
    @field:Size(min = 8, max = 100, message = "La contraseña debe tener entre 8 y 100 caracteres.")
    val newPassword: String = ""
)
