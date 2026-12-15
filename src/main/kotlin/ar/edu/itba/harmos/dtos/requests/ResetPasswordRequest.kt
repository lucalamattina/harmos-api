package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size

data class ResetPasswordRequest(
    @field:NotBlank(message = "El token es obligatorio.")
    val token: String = "",

    @field:NotBlank(message = "La contraseña es obligatoria.")
    @field:Size(min = 8, max = 100, message = "La contraseña debe tener entre 8 y 100 caracteres.")
    val newPassword: String = ""
)
