package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.NotBlank
import javax.validation.constraints.NotNull
import javax.validation.constraints.Positive
import javax.validation.constraints.Size

data class CreateReportRequest(
    @field:NotBlank(message = "El título es obligatorio.")
    @field:Size(max = 255, message = "El título no puede exceder 255 caracteres.")
    val title: String,

    @field:NotNull(message = "Elegí un paciente.")
    @field:Positive(message = "Elegí un paciente válido.")
    val patientId: Long,

    @field:NotNull(message = "Elegí una especialidad.")
    @field:Positive(message = "Elegí una especialidad válida.")
    val specialtyId: Long
)
