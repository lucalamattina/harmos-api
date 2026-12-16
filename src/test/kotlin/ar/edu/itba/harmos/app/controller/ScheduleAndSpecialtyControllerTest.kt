package ar.edu.itba.harmos.app.controller

import ar.edu.itba.harmos.dtos.requests.EditSpecialtyRequest
import ar.edu.itba.harmos.exceptions.GlobalExceptionHandler
import ar.edu.itba.harmos.models.Schedule
import ar.edu.itba.harmos.persistence.ScheduleRepository
import ar.edu.itba.harmos.services.AnnouncementService
import ar.edu.itba.harmos.services.AppUserService
import ar.edu.itba.harmos.services.PatientService
import ar.edu.itba.harmos.services.ScheduleService
import ar.edu.itba.harmos.services.SpecialtyService
import ar.edu.itba.harmos.testutil.Fixtures
import ar.edu.itba.harmos.testutil.bootLikeJsonConverter
import ar.edu.itba.harmos.testutil.mAny
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import java.time.DayOfWeek

class ScheduleAndSpecialtyControllerTest {
    @Nested
    inner class Schedules {
        private lateinit var appUserService: AppUserService
        private lateinit var patientService: PatientService
        private lateinit var scheduleRepository: ScheduleRepository
        private lateinit var mockMvc: MockMvc

        private val doctor = Fixtures.doctor(10)
        private val patient = Fixtures.patient(100)

        @BeforeEach
        fun setUp() {
            appUserService = mock(AppUserService::class.java)
            patientService = mock(PatientService::class.java)
            scheduleRepository = mock(ScheduleRepository::class.java)
            val scheduleService = ScheduleService(scheduleRepository)
            `when`(scheduleRepository.save(mAny<Schedule>())).thenAnswer { it.arguments[0] }
            `when`(appUserService.getAppUserById(10L)).thenReturn(doctor)
            `when`(patientService.getPatientById(100L)).thenReturn(patient)
            mockMvc = MockMvcBuilders.standaloneSetup(ScheduleController(appUserService, scheduleService, patientService))
                .setControllerAdvice(GlobalExceptionHandler())
                .setMessageConverters(bootLikeJsonConverter())
                .build()
        }

        private fun body(doctorId: Long = 10, patientId: Long = 100, extra: String = "\"durationMinutes\":45") =
            """{"dayOfWeek":"TUESDAY","hourFrom":9,"minuteFrom":30,$extra,"doctorUserId":$doctorId,"patientId":$patientId}"""

        @Test
        fun `create with a duration computes the end time`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.hourTo").value(10))
                .andExpect(jsonPath("$.minuteTo").value(15))
                .andExpect(jsonPath("$.doctor.id").value(10))
                .andExpect(jsonPath("$.patient.id").value(100))
        }

        @Test
        fun `create with an explicit end time`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(extra = "\"hourTo\":11,\"minuteTo\":0")))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.hourTo").value(11))
                .andExpect(jsonPath("$.minuteTo").value(0))
        }

        @Test
        fun `create returns 404 when the doctor or patient does not exist`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(doctorId = 99)))
                .andExpect(status().isNotFound).andExpect(jsonPath("$.error").value("No se encontró el terapeuta."))
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(patientId = 99)))
                .andExpect(status().isNotFound).andExpect(jsonPath("$.error").value("No se encontró el paciente."))
        }

        @Test
        fun `create returns 400 for an out-of-range hour`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body().replace("\"hourFrom\":9", "\"hourFrom\":25")))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.hourFrom").value("La hora de inicio debe estar entre 0 y 23."))
        }

        private fun expectRejected(content: String, message: String) {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(content))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.error").value(message))
            verify(scheduleRepository, never()).save(mAny<Schedule>())
        }

        private fun from(hour: Int, minute: Int, end: String) =
            body(extra = end).replace("\"hourFrom\":9,\"minuteFrom\":30", "\"hourFrom\":$hour,\"minuteFrom\":$minute")

        @Test
        fun `create without duration or end time returns 400`() {
            expectRejected(body(extra = "\"hourTo\":11"), "La hora de fin es obligatoria.")
            expectRejected(body(extra = "\"minuteTo\":0"), "La hora de fin es obligatoria.")
        }

        @Test
        fun `create returns 400 when it does not end after it starts`() {
            listOf("\"hourTo\":9,\"minuteTo\":0", "\"hourTo\":9,\"minuteTo\":30", "\"hourTo\":0,\"minuteTo\":0").forEach { end ->
                expectRejected(body(extra = end), "La hora de fin tiene que ser posterior a la de inicio.")
            }
        }

        @Test
        fun `create returns 400 outside the hours of the calendar`() {
            listOf(
                from(7, 59, "\"hourTo\":9,\"minuteTo\":0"),
                from(19, 30, "\"hourTo\":20,\"minuteTo\":1"),
                from(19, 30, "\"durationMinutes\":31"),
                from(23, 30, "\"durationMinutes\":60")
            ).forEach { expectRejected(it, "El horario tiene que estar entre las 08:00 y las 20:00.") }
        }

        @Test
        fun `create accepts the first and last minute of the calendar`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(from(8, 0, "\"hourTo\":20,\"minuteTo\":0")))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.hourFrom").value(8))
                .andExpect(jsonPath("$.hourTo").value(20))
        }

        @Test
        fun `create returns 400 for an exact duplicate`() {
            `when`(
                scheduleRepository.existsByDoctorAndPatientAndDayOfWeekAndHourFromAndMinuteFromAndHourToAndMinuteTo(
                    doctor, patient, DayOfWeek.TUESDAY, 9, 30, 10, 15
                )
            ).thenReturn(true)
            expectRejected(body(), "Ya existe un horario igual: mismo terapeuta, paciente, día y hora.")
        }

        @Test
        fun `findAll filters by doctor and patient`() {
            val s = Schedule(DayOfWeek.MONDAY, 8, 0, 9, 0, doctor, patient, 1L)
            @Suppress("UNCHECKED_CAST")
            val anySpec = mAny(org.springframework.data.jpa.domain.Specification::class.java) as org.springframework.data.jpa.domain.Specification<Schedule>
            `when`(scheduleRepository.findAll(anySpec)).thenReturn(listOf(s))

            mockMvc.perform(get("/schedules").param("doctorId", "10").param("patientId", "100"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$", hasSize<Any>(1)))
                .andExpect(jsonPath("$[0].dayOfWeek").value("MONDAY"))
        }

        @Test
        fun `delete returns 204 and 404`() {
            val s = Schedule(DayOfWeek.MONDAY, 8, 0, 9, 0, doctor, patient, 1L)
            `when`(scheduleRepository.findById(1L)).thenReturn(java.util.Optional.of(s))
            `when`(scheduleRepository.findById(2L)).thenReturn(java.util.Optional.empty())

            mockMvc.perform(delete("/schedules/1")).andExpect(status().isNoContent)
            verify(scheduleRepository).delete(s)
            mockMvc.perform(delete("/schedules/2")).andExpect(status().isNotFound)
        }
    }

    @Nested
    inner class Specialties {
        private lateinit var specialtyService: SpecialtyService
        private lateinit var mockMvc: MockMvc
        private val kine = Fixtures.specialty(1, "Kinesiología")

        @BeforeEach
        fun setUp() {
            specialtyService = mock(SpecialtyService::class.java)
            mockMvc = MockMvcBuilders.standaloneSetup(
                SpecialtyController(specialtyService, mock(AnnouncementService::class.java), mock(ScheduleService::class.java))
            )
                .setControllerAdvice(GlobalExceptionHandler())
                .setMessageConverters(bootLikeJsonConverter())
                .build()
        }

        @Test
        fun `create returns 201 and 400 when it already exists`() {
            `when`(specialtyService.createSpecialty(mAny())).thenReturn(kine).thenReturn(null)

            mockMvc.perform(post("/specialties").contentType(MediaType.APPLICATION_JSON).content("""{"name":"Kinesiología"}"""))
                .andExpect(status().isCreated).andExpect(jsonPath("$.name").value("Kinesiología"))
            mockMvc.perform(post("/specialties").contentType(MediaType.APPLICATION_JSON).content("""{"name":"Kinesiología"}"""))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.error").value("Ya existe una especialidad con ese nombre."))
        }

        @Test
        fun `create returns 400 for an empty name`() {
            mockMvc.perform(post("/specialties").contentType(MediaType.APPLICATION_JSON).content("""{"name":""}"""))
                .andExpect(status().isBadRequest).andExpect(jsonPath("$.errors.name").exists())
        }

        @Test
        fun `getById, search and getAll`() {
            `when`(specialtyService.getSpecialtyById(1L)).thenReturn(kine)
            `when`(specialtyService.getSpecialtyByName("Kinesiología")).thenReturn(kine)
            `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine))

            mockMvc.perform(get("/specialties/1")).andExpect(status().isOk)
            mockMvc.perform(get("/specialties/2")).andExpect(status().isNotFound)
            mockMvc.perform(get("/specialties/search").param("name", "Kinesiología")).andExpect(status().isOk)
            mockMvc.perform(get("/specialties/search").param("name", "Nada")).andExpect(status().isNotFound)
            mockMvc.perform(get("/specialties")).andExpect(status().isOk).andExpect(jsonPath("$", hasSize<Any>(1)))
        }

        @Test
        fun `update returns 200, 404, 409 and 500`() {
            val json = """{"name":"Nuevo"}"""
            `when`(specialtyService.updateSpecialty(org.mockito.Mockito.anyLong(), mAny<EditSpecialtyRequest>()))
                .thenReturn(kine)
                .thenReturn(null)
                .thenThrow(IllegalArgumentException("Ya existe una especialidad con ese nombre."))
                .thenThrow(IllegalStateException("db"))

            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk)
            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isNotFound)
            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isConflict).andExpect(jsonPath("$.error").value("Ya existe una especialidad con ese nombre."))
            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isInternalServerError)
        }

        @Test
        fun `delete returns 204, 404 and 409 when in use`() {
            `when`(specialtyService.deletePatientById(1L)).thenReturn(true)
            `when`(specialtyService.deletePatientById(2L)).thenReturn(false)
            `when`(specialtyService.deletePatientById(3L)).thenThrow(DataIntegrityViolationException("fk"))

            mockMvc.perform(delete("/specialties/1")).andExpect(status().isNoContent)
            mockMvc.perform(delete("/specialties/2")).andExpect(status().isNotFound)
            mockMvc.perform(delete("/specialties/3"))
                .andExpect(status().isConflict)
                .andExpect(jsonPath("$.error").value("No se puede eliminar esta especialidad porque tiene informes."))
        }
    }
}
