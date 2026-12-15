package ar.edu.itba.harmos.dtos.requests

import ar.edu.itba.harmos.models.PatientStatus
import javax.validation.constraints.Size

data class EditPatientRequest(
    @field:Size(max = 255, message = "El nombre no puede exceder 255 caracteres.")
    val firstName: String?,

    @field:Size(max = 255, message = "El apellido no puede exceder 255 caracteres.")
    val lastName: String?,

    @field:Size(max = 50, message = "El teléfono no puede exceder 50 caracteres.")
    val phone: String?,

    val status: PatientStatus?,

    // If present, replaces the entire doctors list (empty list removes all doctors).
    val doctorIds: List<Long>?
)
