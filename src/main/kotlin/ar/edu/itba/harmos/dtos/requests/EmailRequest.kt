package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.Email
import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size

data class EmailRequest(
    @field:NotBlank(message = "El email del destinatario es obligatorio.")
    @field:Email(message = "El email del destinatario no es válido.")
    @field:Size(max = 255, message = "El email del destinatario no puede exceder 255 caracteres.")
    val to: String,

    @field:NotBlank(message = "El asunto es obligatorio.")
    @field:Size(max = 255, message = "El asunto no puede exceder 255 caracteres.")
    val subject: String,

    @field:NotBlank(message = "El cuerpo del mail es obligatorio.")
    val body: String
)
