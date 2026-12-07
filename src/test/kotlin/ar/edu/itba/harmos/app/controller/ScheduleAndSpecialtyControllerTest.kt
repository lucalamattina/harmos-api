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

    // ───────────────────────── /schedules ─────────────────────────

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
            // ScheduleService real con repositorio mockeado: se testea el cálculo de horarios end-to-end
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
        fun `create con duracion calcula el fin`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.hourTo").value(10))
                .andExpect(jsonPath("$.minuteTo").value(15))
                .andExpect(jsonPath("$.doctor.id").value(10))
                .andExpect(jsonPath("$.patient.id").value(100))
        }

        @Test
        fun `create con hora de fin explicita`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(extra = "\"hourTo\":11,\"minuteTo\":0")))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.hourTo").value(11))
                .andExpect(jsonPath("$.minuteTo").value(0))
        }

        @Test
        fun `create 404 si el doctor o el paciente no existen`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(doctorId = 99)))
                .andExpect(status().isNotFound).andExpect(jsonPath("$.error").value("Doctor not found"))
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(patientId = 99)))
                .andExpect(status().isNotFound).andExpect(jsonPath("$.error").value("Patient not found"))
        }

        @Test
        fun `create 400 con hora fuera de rango`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body().replace("\"hourFrom\":9", "\"hourFrom\":25")))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errors.hourFrom").exists())
        }

        /**
         * BUG documentado: sin durationMinutes ni hourTo/minuteTo el service lanza
         * IllegalArgumentException, que el GlobalExceptionHandler convierte en 500 en vez de 400.
         */
        @Test
        fun `create sin duracion ni hora de fin responde 500 (bug conocido)`() {
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(body(extra = "\"hourTo\":11")))
                .andExpect(status().isInternalServerError)
            verify(scheduleRepository, never()).save(mAny<Schedule>())
        }

        /**
         * BUG documentado: no se valida que el turno termine el mismo día. 23:30 + 60 minutos
         * se guarda como hourTo = 24, que no es una hora válida.
         */
        @Test
        fun `create que cruza la medianoche guarda hourTo 24 (bug conocido)`() {
            val late = """{"dayOfWeek":"FRIDAY","hourFrom":23,"minuteFrom":30,"durationMinutes":60,"doctorUserId":10,"patientId":100}"""
            mockMvc.perform(post("/schedules").contentType(MediaType.APPLICATION_JSON).content(late))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.hourTo").value(24))
        }

        @Test
        fun `findAll filtra por doctor y paciente`() {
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
        fun `delete 204 y 404`() {
            val s = Schedule(DayOfWeek.MONDAY, 8, 0, 9, 0, doctor, patient, 1L)
            `when`(scheduleRepository.findById(1L)).thenReturn(java.util.Optional.of(s))
            `when`(scheduleRepository.findById(2L)).thenReturn(java.util.Optional.empty())

            mockMvc.perform(delete("/schedules/1")).andExpect(status().isNoContent)
            verify(scheduleRepository).delete(s)
            mockMvc.perform(delete("/schedules/2")).andExpect(status().isNotFound)
        }
    }

    // ───────────────────────── /specialties ─────────────────────────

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
        fun `create 201 y 400 si ya existe`() {
            `when`(specialtyService.createSpecialty(mAny())).thenReturn(kine).thenReturn(null)

            mockMvc.perform(post("/specialties").contentType(MediaType.APPLICATION_JSON).content("""{"name":"Kinesiología","data":null}"""))
                .andExpect(status().isCreated).andExpect(jsonPath("$.name").value("Kinesiología"))
            mockMvc.perform(post("/specialties").contentType(MediaType.APPLICATION_JSON).content("""{"name":"Kinesiología","data":null}"""))
                .andExpect(status().isBadRequest)
        }

        @Test
        fun `create 400 con nombre vacio`() {
            mockMvc.perform(post("/specialties").contentType(MediaType.APPLICATION_JSON).content("""{"name":"","data":null}"""))
                .andExpect(status().isBadRequest).andExpect(jsonPath("$.errors.name").exists())
        }

        @Test
        fun `getById search y getAll`() {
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
        fun `update 200 404 409 y 500`() {
            val json = """{"name":"Nuevo","data":null}"""
            `when`(specialtyService.updateSpecialty(org.mockito.Mockito.anyLong(), mAny<EditSpecialtyRequest>()))
                .thenReturn(kine)
                .thenReturn(null)
                .thenThrow(IllegalArgumentException("Specialty with name 'Nuevo' already exists"))
                .thenThrow(IllegalStateException("db"))

            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk)
            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isNotFound)
            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isConflict).andExpect(jsonPath("$.error").value("Specialty with name 'Nuevo' already exists"))
            mockMvc.perform(put("/specialties/1").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isInternalServerError)
        }

        @Test
        fun `delete 204 404 y 409 si esta en uso`() {
            `when`(specialtyService.deletePatientById(1L)).thenReturn(true)
            `when`(specialtyService.deletePatientById(2L)).thenReturn(false)
            `when`(specialtyService.deletePatientById(3L)).thenThrow(DataIntegrityViolationException("fk"))

            mockMvc.perform(delete("/specialties/1")).andExpect(status().isNoContent)
            mockMvc.perform(delete("/specialties/2")).andExpect(status().isNotFound)
            mockMvc.perform(delete("/specialties/3"))
                .andExpect(status().isConflict)
                .andExpect(jsonPath("$.error").value("Cannot delete specialty because it is still in use."))
        }
    }
}
