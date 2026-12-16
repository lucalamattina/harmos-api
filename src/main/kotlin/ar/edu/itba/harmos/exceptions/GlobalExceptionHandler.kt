package ar.edu.itba.harmos.exceptions

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler

@ControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(RuntimeException::class)
    fun handleRuntimeException(e: RuntimeException): ResponseEntity<Map<String, String>> {
        return ResponseEntity(mapOf("error" to "Ocurrió un error inesperado."), HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @ExceptionHandler(NoSuchElementException::class)
    fun handleNotFound(e: NoSuchElementException): ResponseEntity<Map<String, String>> {
        return ResponseEntity(mapOf("error" to "No se encontró lo que buscabas."), HttpStatus.NOT_FOUND)
    }

    @ExceptionHandler(UserHasReportsException::class)
    fun handleUserHasReports(e: UserHasReportsException): ResponseEntity<Map<String, String?>> {
        return ResponseEntity(mapOf("error" to e.message), HttpStatus.CONFLICT)
    }

    @ExceptionHandler(InvalidScheduleException::class)
    fun handleInvalidSchedule(e: InvalidScheduleException): ResponseEntity<Map<String, String?>> {
        return ResponseEntity(mapOf("error" to e.message), HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(e: MethodArgumentNotValidException): ResponseEntity<Map<String, Any>> {
        val errors = e.bindingResult.fieldErrors.associate { it.field to (it.defaultMessage ?: "Valor inválido.") }
        return ResponseEntity(mapOf("errors" to errors), HttpStatus.BAD_REQUEST)
    }
}
