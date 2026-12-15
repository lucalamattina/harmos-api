package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.Email
import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size

data class CreateAppUserRequest(
    @field:NotBlank(message = "El email es obligatorio.")
    @field:Email(message = "Ingresá un email válido.")
    @field:Size(max = 255, message = "El email no puede exceder 255 caracteres.")
    val email: String,

    @field:NotBlank(message = "La contraseña es obligatoria.")
    @field:Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres.")
    val password: String,

    @field:NotBlank(message = "El nombre es obligatorio.")
    @field:Size(max = 255, message = "El nombre no puede exceder 255 caracteres.")
    val firstName: String,

    @field:NotBlank(message = "El apellido es obligatorio.")
    @field:Size(max = 255, message = "El apellido no puede exceder 255 caracteres.")
    val lastName: String,

    @field:NotBlank(message = "El teléfono es obligatorio.")
    @field:Size(max = 50, message = "El teléfono no puede exceder 50 caracteres.")
    val phone: String,

    val specialty: String? = null,
    val roles: List<String>? = emptyList()
)
