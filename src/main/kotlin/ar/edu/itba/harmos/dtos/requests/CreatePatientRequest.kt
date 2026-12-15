package ar.edu.itba.harmos.dtos.requests

import ar.edu.itba.harmos.models.PatientStatus
import javax.validation.constraints.NotBlank
import javax.validation.constraints.NotNull
import javax.validation.constraints.Size

data class CreatePatientRequest(
    @field:NotBlank(message = "El nombre es obligatorio.")
    @field:Size(max = 255, message = "El nombre no puede exceder 255 caracteres.")
    val firstName: String,

    @field:NotBlank(message = "El apellido es obligatorio.")
    @field:Size(max = 255, message = "El apellido no puede exceder 255 caracteres.")
    val lastName: String,

    @field:NotBlank(message = "El teléfono es obligatorio.")
    @field:Size(max = 50, message = "El teléfono no puede exceder 50 caracteres.")
    val phone: String,

    @field:NotNull(message = "El estado es obligatorio.")
    val status: PatientStatus = PatientStatus.PENDING,

    val doctorIds: List<Long>? = null
)
