package ar.edu.itba.harmos.integration

import ar.edu.itba.harmos.dtos.requests.CreateAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.CreatePatientRequest
import ar.edu.itba.harmos.dtos.requests.CreateSpecialtyRequest
import ar.edu.itba.harmos.dtos.requests.CreateReportRequest
import ar.edu.itba.harmos.dtos.requests.EditAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.EditAppUserRequest
import ar.edu.itba.harmos.dtos.requests.EditPatientRequest
import ar.edu.itba.harmos.dtos.requests.EditReportRequest
import ar.edu.itba.harmos.dtos.requests.EditSpecialtyRequest
import ar.edu.itba.harmos.dtos.requests.ForgotPasswordRequest
import ar.edu.itba.harmos.dtos.requests.ResetPasswordRequest
import ar.edu.itba.harmos.models.PatientStatus
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import javax.validation.Validator

@SpringBootTest
class JsonBindingTest {
    @Autowired private lateinit var mapper: ObjectMapper
    @Autowired private lateinit var validator: Validator

    @Test
    fun `requests deserialize when every field is present`() {
        val req = mapper.readValue("""{"title":"a","content":"b","specialties":["Kine"]}""", CreateAnnouncementRequest::class.java)
        assertThat(req.specialties).containsExactly("Kine")
    }

    @Test
    fun `specialty requests read the name and ignore other fields`() {
        listOf("""{"name":"Kine"}""", """{"name":"Kine","data":"Adultos"}""").forEach { json ->
            assertThat(mapper.readValue(json, CreateSpecialtyRequest::class.java).name).isEqualTo("Kine")
            assertThat(mapper.readValue(json, EditSpecialtyRequest::class.java).name).isEqualTo("Kine")
        }
    }

    @Test
    fun `fields that are not sent take their default value`() {
        assertThat(mapper.readValue("""{"title":"a","content":"b"}""", CreateAnnouncementRequest::class.java).specialties).isEmpty()
        assertThat(mapper.readValue("""{"firstName":"a","lastName":"b","phone":"1"}""", CreatePatientRequest::class.java).status)
            .isEqualTo(PatientStatus.PENDING)
        assertThat(mapper.readValue("""{"firstName":"a","lastName":"b","phone":"1","status":"ACTIVE"}""", CreatePatientRequest::class.java).status)
            .isEqualTo(PatientStatus.ACTIVE)
        assertThat(mapper.readValue("{}", ForgotPasswordRequest::class.java).email).isEmpty()
        assertThat(mapper.readValue("{}", ResetPasswordRequest::class.java)).isEqualTo(ResetPasswordRequest())
    }

    @Test
    fun `edit requests leave the fields that are not sent as null`() {
        assertThat(mapper.readValue("{}", EditAnnouncementRequest::class.java)).isEqualTo(EditAnnouncementRequest(null, null))
        assertThat(mapper.readValue("{}", EditAppUserRequest::class.java)).isEqualTo(EditAppUserRequest(null, null, null))
        assertThat(mapper.readValue("{}", EditPatientRequest::class.java)).isEqualTo(EditPatientRequest(null, null, null, null, null))
        assertThat(mapper.readValue("{}", EditReportRequest::class.java)).isEqualTo(EditReportRequest())
    }

    @Test
    fun `ids and hours that are not sent are rejected by their validation`() {
        val report = mapper.readValue("""{"title":"a"}""", CreateReportRequest::class.java)
        assertThat(validator.validate(report).map { it.message })
            .containsExactlyInAnyOrder("Elegí un paciente válido.", "Elegí una especialidad válida.")
    }
}
