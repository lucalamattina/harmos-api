package ar.edu.itba.harmos.dtos.requests

import javax.validation.constraints.Positive
import javax.validation.constraints.Size

data class EditReportRequest(
    @field:Size(max = 255, message = "El título no puede exceder 255 caracteres.")
    val title: String? = null,

    @field:Positive(message = "Elegí un paciente válido.")
    val patientId: Long? = null,

    @field:Positive(message = "Elegí una especialidad válida.")
    val specialtyId: Long? = null
)
