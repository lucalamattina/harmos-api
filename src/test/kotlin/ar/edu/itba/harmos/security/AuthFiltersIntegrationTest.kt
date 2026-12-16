package ar.edu.itba.harmos.security

import ar.edu.itba.harmos.common.constants.SecurityConstants
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Role
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.RoleRepository
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.security.Keys
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.annotation.Transactional
import java.util.Date

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthFiltersIntegrationTest {
    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var appUserRepository: AppUserRepository
    @Autowired private lateinit var roleRepository: RoleRepository
    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    private val email = "login.test@harmos.com"
    private val password = "claveSegura123"

    @BeforeEach
    fun createUser() {
        val role = roleRepository.findByRole("DOCTOR") ?: roleRepository.save(Role("DOCTOR"))
        appUserRepository.save(
            AppUser(email, passwordEncoder.encode(password), "Login", "Test", "11", roles = mutableSetOf(role))
        )
    }

    private fun login(body: String) =
        mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON).content(body))

    private fun key() = Keys.hmacShaKeyFor(SecurityConstants.KEY.toByteArray())

    private fun token(
        roles: Any? = listOf("DOCTOR"),
        expiration: Date = Date(System.currentTimeMillis() + 60_000),
        signingKey: java.security.Key = key()
    ): String {
        val builder = Jwts.builder().setSubject("1").claim("email", email).setExpiration(expiration)
        if (roles != null) builder.claim("roles", roles)
        return builder.signWith(signingKey, SignatureAlgorithm.HS512).compact()
    }

    @Test
    fun `successful login returns a JWT with id, email and roles`() {
        val result = login("""{"email":"$email","password":"$password"}""")
            .andExpect(status().isOk)
            .andExpect(header().exists("token"))
            .andExpect(jsonPath("$.email").value(email))
            .andReturn()

        val jwt = result.response.getHeader("token")!!
        val claims = Jwts.parserBuilder().setSigningKey(key()).build().parseClaimsJws(jwt).body
        val user = appUserRepository.findByEmail(email)!!
        assertThat(claims.subject).isEqualTo(user.id.toString())
        assertThat(claims["email"]).isEqualTo(email)
        assertThat(claims["roles"] as List<*>).containsExactly("DOCTOR")
        assertThat(claims.expiration).isAfter(Date())
        assertThat(result.response.contentAsString).contains(jwt)
    }

    @Test
    fun `login with a differently cased email also works`() {
        login("""{"email":"LOGIN.TEST@harmos.com","password":"$password"}""").andExpect(status().isOk)
    }

    @Test
    fun `login with a wrong password returns 401 as JSON`() {
        login("""{"email":"$email","password":"incorrecta"}""")
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.error", equalTo("Usuario o contraseña incorrecta")))
    }

    @Test
    fun `login of an unknown user returns 401`() {
        login("""{"email":"nadie@harmos.com","password":"x"}""").andExpect(status().isUnauthorized)
    }

    @Test
    fun `login with blank fields returns 401 and asks for both fields`() {
        for (body in listOf("""{"email":"","password":""}""", """{"email":"$email","password":" "}""", "{}")) {
            login(body)
                .andExpect(status().isUnauthorized)
                .andExpect(jsonPath("$.error").value("Completá el email y la contraseña."))
        }
    }

    @Test
    fun `login with a malformed body returns 401 and says it is not valid`() {
        for (body in listOf("no es json", "")) {
            login(body)
                .andExpect(status().isUnauthorized)
                .andExpect(jsonPath("$.error").value("El pedido de inicio de sesión no es válido."))
        }
    }

    @Test
    fun `login that fails unexpectedly does not expose the cause`() {
        for (body in listOf("null", """{"email":null,"password":"x"}""")) {
            login(body)
                .andExpect(status().isUnauthorized)
                .andExpect(jsonPath("$.error").value("No se pudo iniciar sesión. Probá de nuevo en unos minutos."))
        }
    }

    @Test
    fun `valid token grants access`() {
        mockMvc.perform(get("/specialties").header("Authorization", "Bearer ${token()}"))
            .andExpect(status().isOk)
    }

    @Test
    fun `returns 401 without a header`() {
        mockMvc.perform(get("/specialties"))
            .andExpect(status().isUnauthorized)
            .andExpect(content().string(containsString("Unauthorized")))
    }

    @Test
    fun `header without Bearer prefix is ignored and returns 401`() {
        mockMvc.perform(get("/specialties").header("Authorization", token())).andExpect(status().isUnauthorized)
    }

    @Test
    fun `garbage token, wrong key or missing roles returns 401`() {
        val otherKey = Keys.hmacShaKeyFor("otra-clave-distinta-otra-clave-distinta-otra-clave-distinta-1234567890".toByteArray())
        for (bad in listOf("abc.def.ghi", token(signingKey = otherKey), token(roles = null))) {
            mockMvc.perform(get("/specialties").header("Authorization", "Bearer $bad"))
                .andExpect(status().isUnauthorized)
        }
    }

    @Test
    fun `expired token returns 401`() {
        mockMvc.perform(get("/specialties").header("Authorization", "Bearer ${token(expiration = Date(System.currentTimeMillis() - 1000))}"))
            .andExpect(status().isUnauthorized)
            .andExpect(content().string(containsString("Unauthorized")))
    }

    @Test
    fun `token roles decide access to admin endpoints`() {
        val body = """{"name":"Especialidad de test"}"""
        mockMvc.perform(post("/specialties").header("Authorization", "Bearer ${token()}").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden)
        mockMvc.perform(post("/specialties").header("Authorization", "Bearer ${token(listOf("ADMINISTRATOR"))}").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated)
    }
}
