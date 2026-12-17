package ar.edu.itba.harmos.dtos.requests

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.time.DayOfWeek
import javax.validation.Validation

class ValidationMessagesTest {
    private val validator = Validation.buildDefaultValidatorFactory().validator
    private val long = "a".repeat(256)

    @TestFactory
    fun `invalid requests are explained in Spanish`(): List<DynamicTest> = listOf(
        EditAppUserRequest(long, long, "1".repeat(51)) to listOf(
            "El nombre no puede exceder 255 caracteres.",
            "El apellido no puede exceder 255 caracteres.",
            "El teléfono no puede exceder 50 caracteres."
        ),
        CreateScheduleRequest(DayOfWeek.MONDAY, 9, 60, 24, 60, 0, 0, 0) to listOf(
            "Los minutos de inicio deben estar entre 0 y 59.",
            "La hora de fin debe estar entre 0 y 23.",
            "Los minutos de fin deben estar entre 0 y 59.",
            "La duración debe ser mayor a 0 minutos.",
            "Elegí un terapeuta válido.",
            "Elegí un paciente válido."
        ),
        EditReportRequest(title = long, patientId = 0, specialtyId = 0) to listOf(
            "El título no puede exceder 255 caracteres.",
            "Elegí un paciente válido.",
            "Elegí una especialidad válida."
        ),
        CreateSpecialtyRequest("") to listOf("El nombre es obligatorio."),
        EditSpecialtyRequest(long) to listOf("El nombre no puede exceder 255 caracteres."),
        CreateAnnouncementRequest("", "", emptyList()) to listOf("El título es obligatorio.", "El contenido es obligatorio."),
        ChangePasswordRequest("", "1234567") to listOf("La contraseña actual es obligatoria.", "La contraseña debe tener entre 8 y 100 caracteres."),
        ResetPasswordRequest("token", "1234567") to listOf("La contraseña debe tener entre 8 y 100 caracteres.")
    ).map { (request, messages) ->
        dynamicTest(request::class.simpleName) {
            assertThat(validator.validate(request).map { it.message }).containsExactlyInAnyOrderElementsOf(messages)
        }
    }
}
