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

/**
 * Usa el ObjectMapper real de la aplicación. El proyecto no tiene jackson-module-kotlin,
 * así que Jackson construye los data classes por nombre de parámetro pero ignora los
 * valores por defecto de Kotlin.
 */
@SpringBootTest
class JsonBindingTest {

    @Autowired private lateinit var mapper: ObjectMapper

    @Test
    fun `los requests se deserializan cuando vienen todos los campos`() {
        val req = mapper.readValue("""{"title":"a","content":"b","specialties":["Kine"]}""", CreateAnnouncementRequest::class.java)
        assertThat(req.specialties).containsExactly("Kine")
    }

    /**
     * BUG documentado: CreateAnnouncementRequest.specialties es "opcional" (default emptyList()),
     * pero si el cliente no lo manda Jackson pasa null y Kotlin lanza NPE: POST /announcements
     * sin "specialties" responde 500. Lo mismo pasa con CreatePatientRequest.status.
     * Se arregla agregando com.fasterxml.jackson.module:jackson-module-kotlin.
     */
    @Test
    fun `los defaults de Kotlin no se aplican al deserializar (bug conocido)`() {
        assertThatThrownBy { mapper.readValue("""{"title":"a","content":"b"}""", CreateAnnouncementRequest::class.java) }
            .isInstanceOf(ValueInstantiationException::class.java)
            .hasMessageContaining("specialties")
        assertThatThrownBy { mapper.readValue("""{"firstName":"a","lastName":"b","phone":"1"}""", CreatePatientRequest::class.java) }
            .isInstanceOf(ValueInstantiationException::class.java)
        // con el campo explícito funciona
        assertThat(mapper.readValue("""{"firstName":"a","lastName":"b","phone":"1","status":"ACTIVE"}""", CreatePatientRequest::class.java).status)
            .isEqualTo(PatientStatus.ACTIVE)
    }
}
