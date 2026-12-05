package ar.edu.itba.harmos.security

import ar.edu.itba.harmos.common.constants.SecurityConstants
import ar.edu.itba.harmos.models.AppUserRole
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.security.Keys
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request

/**
 * The thesis report (section 4.6.6) marks these endpoints as Admin-only.
 * Checks the rule is enforced by the server, not only hidden in the UI.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminOnlyEndpointsSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    private fun token(roles: List<String>, userId: Long = 999): String =
        Jwts.builder()
            .setSubject(userId.toString())
            .claim("email", "t@t.com")
            .claim("roles", roles)
            .signWith(Keys.hmacShaKeyFor(SecurityConstants.KEY.toByteArray()), SignatureAlgorithm.HS512)
            .compact()

    private fun status(method: HttpMethod, path: String, body: String?, roles: List<String>): Int {
        val builder = request(method, path).header("Authorization", "Bearer ${token(roles)}")
        if (body != null) builder.contentType(MediaType.APPLICATION_JSON).content(body)
        return mockMvc.perform(builder).andReturn().response.status
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("adminOnlyEndpoints")
    fun `doctor gets 403 on admin-only endpoint`(method: HttpMethod, path: String, body: String?) {
        assertThat(status(method, path, body, listOf(AppUserRole.DOCTOR.roleName))).isEqualTo(403)
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("adminOnlyEndpoints")
    fun `administrator is not rejected by security on admin-only endpoint`(method: HttpMethod, path: String, body: String?) {
        assertThat(status(method, path, body, listOf(AppUserRole.ADMINISTRATOR.roleName))).isNotEqualTo(403)
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("authorOrAdminEndpoints")
    fun `doctor is not rejected by security on author-or-admin endpoint`(method: HttpMethod, path: String, body: String?) {
        // The controller decides author-or-admin; with an empty database it answers 404, never a security 403.
        assertThat(status(method, path, body, listOf(AppUserRole.DOCTOR.roleName))).isNotEqualTo(403)
    }

    companion object {
        @JvmStatic
        fun adminOnlyEndpoints() = listOf(
            Arguments.of(HttpMethod.POST, "/announcements", """{"title":"Titulo valido","content":"Contenido valido de prueba","specialties":[]}"""),
            Arguments.of(HttpMethod.PUT, "/specialties/1", """{"name":"X"}"""),
            Arguments.of(HttpMethod.DELETE, "/specialties/1", null),
            Arguments.of(HttpMethod.POST, "/users/1/specialties/1", null),
            Arguments.of(HttpMethod.POST, "/users/create-reset-token?email=a@b.com", null),
            Arguments.of(HttpMethod.POST, "/announcements/1/files", null),
            Arguments.of(HttpMethod.DELETE, "/announcements/1/files?fileUrl=x&type=image", null),
            Arguments.of(HttpMethod.POST, "/notifications", """{"message":"x"}"""),
            // Spring MVC also routes paths with a trailing slash; the rules must cover them too.
            Arguments.of(HttpMethod.POST, "/announcements/", """{"title":"Titulo valido","content":"Contenido valido de prueba","specialties":[]}"""),
            Arguments.of(HttpMethod.PUT, "/specialties/1/", """{"name":"X"}"""),
            Arguments.of(HttpMethod.DELETE, "/specialties/1/", null),
            Arguments.of(HttpMethod.POST, "/users/1/specialties/1/", null),
            Arguments.of(HttpMethod.POST, "/users/create-reset-token/?email=a@b.com", null),
            Arguments.of(HttpMethod.POST, "/users/", """{"email":"n@n.com"}"""),
            Arguments.of(HttpMethod.POST, "/patients/", """{"firstName":"A"}"""),
            Arguments.of(HttpMethod.POST, "/schedules/", """{"dayOfWeek":"MONDAY"}"""),
            Arguments.of(HttpMethod.POST, "/specialties/", """{"name":"X"}"""),
        )

        @JvmStatic
        fun authorOrAdminEndpoints() = listOf(
            Arguments.of(HttpMethod.PUT, "/announcements/1", """{"title":"Titulo valido","content":"Contenido valido de prueba","specialties":[]}"""),
            Arguments.of(HttpMethod.DELETE, "/announcements/1", null),
        )
    }
}
