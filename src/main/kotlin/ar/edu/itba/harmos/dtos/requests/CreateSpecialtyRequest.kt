package ar.edu.itba.harmos.dtos.requests

import com.fasterxml.jackson.annotation.JsonCreator
import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size

data class CreateSpecialtyRequest @JsonCreator(mode = JsonCreator.Mode.PROPERTIES) constructor(
    @field:NotBlank(message = "El nombre es obligatorio.")
    @field:Size(max = 255, message = "El nombre no puede exceder 255 caracteres.")
    val name: String
)
