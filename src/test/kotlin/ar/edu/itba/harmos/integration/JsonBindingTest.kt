package ar.edu.itba.harmos.integration

import ar.edu.itba.harmos.dtos.requests.CreateAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.CreatePatientRequest
import ar.edu.itba.harmos.models.PatientStatus
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.exc.ValueInstantiationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest
class JsonBindingTest {
    @Autowired private lateinit var mapper: ObjectMapper

    @Test
    fun `requests deserialize when every field is present`() {
        val req = mapper.readValue("""{"title":"a","content":"b","specialties":["Kine"]}""", CreateAnnouncementRequest::class.java)
        assertThat(req.specialties).containsExactly("Kine")
    }

    @Test
    fun `Kotlin default values are not applied on deserialization`() {
        assertThatThrownBy { mapper.readValue("""{"title":"a","content":"b"}""", CreateAnnouncementRequest::class.java) }
            .isInstanceOf(ValueInstantiationException::class.java)
            .hasMessageContaining("specialties")
        assertThatThrownBy { mapper.readValue("""{"firstName":"a","lastName":"b","phone":"1"}""", CreatePatientRequest::class.java) }
            .isInstanceOf(ValueInstantiationException::class.java)
        assertThat(mapper.readValue("""{"firstName":"a","lastName":"b","phone":"1","status":"ACTIVE"}""", CreatePatientRequest::class.java).status)
            .isEqualTo(PatientStatus.ACTIVE)
    }
}
