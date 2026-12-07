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
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.hamcrest.Matchers.containsString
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

/**
 * Login (AuthenticationFilter) y validación del JWT (AuthorizationFilter) con la cadena de
 * seguridad real de la aplicación sobre H2.
 */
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

    // ───────────────────────── AuthenticationFilter ─────────────────────────

    @Test
    fun `login correcto devuelve un JWT con id email y roles`() {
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
    fun `login con email en otra capitalizacion tambien funciona`() {
        login("""{"email":"LOGIN.TEST@harmos.com","password":"$password"}""").andExpect(status().isOk)
    }

    @Test
    fun `login con clave incorrecta responde 401 en JSON`() {
        login("""{"email":"$email","password":"incorrecta"}""")
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.error", containsString("Authentication failed")))
    }

    @Test
    fun `login de usuario inexistente responde 401`() {
        login("""{"email":"nadie@harmos.com","password":"x"}""").andExpect(status().isUnauthorized)
    }

    /**
     * BUG documentado: con email/clave vacíos o JSON inválido el filtro lanza RuntimeException
     * (no AuthenticationException), que no pasa por unsuccessfulAuthentication: en vez de un
     * 400/401 limpio la excepción se propaga y el servidor responde 500.
     */
    @Test
    fun `login con campos vacios o JSON invalido propaga la excepcion (bug conocido)`() {
        assertThatThrownBy { login("""{"email":"","password":""}""") }
            .hasRootCauseMessage("Email and password are required")
        assertThatThrownBy { login("no es json") }
            .hasMessageContaining("Invalid request format")
    }

    // ───────────────────────── AuthorizationFilter ─────────────────────────

    @Test
    fun `token valido da acceso`() {
        mockMvc.perform(get("/specialties").header("Authorization", "Bearer ${token()}"))
            .andExpect(status().isOk)
    }

    @Test
    fun `sin header responde 401`() {
        mockMvc.perform(get("/specialties"))
            .andExpect(status().isUnauthorized)
            .andExpect(content().string(containsString("Unauthorized")))
    }

    @Test
    fun `header sin prefijo Bearer se ignora y responde 401`() {
        mockMvc.perform(get("/specialties").header("Authorization", token())).andExpect(status().isUnauthorized)
    }

    @Test
    fun `token basura, firmado con otra clave o sin roles responde 401`() {
        val otherKey = Keys.hmacShaKeyFor("otra-clave-distinta-otra-clave-distinta-otra-clave-distinta-1234567890".toByteArray())
        for (bad in listOf("abc.def.ghi", token(signingKey = otherKey), token(roles = null))) {
            mockMvc.perform(get("/specialties").header("Authorization", "Bearer $bad"))
                .andExpect(status().isUnauthorized)
        }
    }

    @Test
    fun `token vencido responde 401`() {
        // Nota: authenticate() atrapa ExpiredJwtException y devuelve null, así que la rama
        // "Token expired" de doFilterInternal nunca se ejecuta: el 401 lo da el entry point.
        mockMvc.perform(get("/specialties").header("Authorization", "Bearer ${token(expiration = Date(System.currentTimeMillis() - 1000))}"))
            .andExpect(status().isUnauthorized)
            .andExpect(content().string(containsString("Unauthorized")))
    }

    @Test
    fun `los roles del token deciden el acceso a endpoints de admin`() {
        val body = """{"name":"Especialidad de test","data":null}"""
        mockMvc.perform(post("/specialties").header("Authorization", "Bearer ${token()}").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden)
        mockMvc.perform(post("/specialties").header("Authorization", "Bearer ${token(listOf("ADMINISTRATOR"))}").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated)
    }
}
