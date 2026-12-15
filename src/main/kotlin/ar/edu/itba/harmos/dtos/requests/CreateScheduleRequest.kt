package ar.edu.itba.harmos.dtos.requests

import java.time.DayOfWeek
import javax.validation.constraints.Max
import javax.validation.constraints.Min
import javax.validation.constraints.NotNull
import javax.validation.constraints.Positive

data class CreateScheduleRequest(
    @field:NotNull(message = "El día es obligatorio.")
    val dayOfWeek: DayOfWeek,

    @field:NotNull(message = "La hora de inicio es obligatoria.")
    @field:Min(0, message = "La hora de inicio debe estar entre 0 y 23.")
    @field:Max(23, message = "La hora de inicio debe estar entre 0 y 23.")
    val hourFrom: Int,

    @field:NotNull(message = "Los minutos de inicio son obligatorios.")
    @field:Min(0, message = "Los minutos de inicio deben estar entre 0 y 59.")
    @field:Max(59, message = "Los minutos de inicio deben estar entre 0 y 59.")
    val minuteFrom: Int,

    @field:Min(0, message = "La hora de fin debe estar entre 0 y 23.")
    @field:Max(23, message = "La hora de fin debe estar entre 0 y 23.")
    val hourTo: Int? = null,

    @field:Min(0, message = "Los minutos de fin deben estar entre 0 y 59.")
    @field:Max(59, message = "Los minutos de fin deben estar entre 0 y 59.")
    val minuteTo: Int? = null,

    @field:Positive(message = "La duración debe ser mayor a 0 minutos.")
    val durationMinutes: Int? = null,

    @field:NotNull(message = "Elegí un terapeuta.")
    @field:Positive(message = "Elegí un terapeuta válido.")
    val doctorUserId: Long,

    @field:NotNull(message = "Elegí un paciente.")
    @field:Positive(message = "Elegí un paciente válido.")
    val patientId: Long
)
