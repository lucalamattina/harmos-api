package ar.edu.itba.harmos.integration

import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.AppUserRole
import ar.edu.itba.harmos.models.Role
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.RoleRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class ChangePasswordTest {
    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var users: AppUserRepository
    @Autowired private lateinit var roles: RoleRepository
    @Autowired private lateinit var encoder: PasswordEncoder

    private val email = "change-password@example.com"
    private lateinit var user: AppUser

    @BeforeEach
    fun createTherapist() {
        val doctor = roles.findByRole(AppUserRole.DOCTOR.roleName) ?: roles.save(Role(role = AppUserRole.DOCTOR.roleName))
        user = users.save(AppUser(email, encoder.encode("Actual123"), "Ana", "Paz", "11-4455-1023", roles = mutableSetOf(doctor)))
    }

    @AfterEach
    fun deleteTherapist() = users.delete(user)

    private fun logIn(password: String) = mockMvc.perform(
        post("/authenticate").contentType(MediaType.APPLICATION_JSON).content("""{"email":"$email","password":"$password"}""")
    )

    private fun change(current: String, new: String) = mockMvc.perform(
        post("/users/me/password")
            .header("Authorization", "Bearer ${logIn("Actual123").andReturn().response.getHeader("token")}")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""{"currentPassword":"$current","newPassword":"$new"}""")
    )

    @Test
    fun `a therapist changes their own password and logs in with it`() {
        change("Actual123", "Nueva1234").andExpect(status().isNoContent)
        logIn("Nueva1234").andExpect(status().isOk)
        logIn("Actual123").andExpect(status().isUnauthorized)
    }

    @Test
    fun `a wrong current password is a 400 and keeps the old one`() {
        change("otra", "Nueva1234")
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errors.currentPassword").value("La contraseña actual no es correcta."))
        logIn("Actual123").andExpect(status().isOk)
    }

    @Test
    fun `it needs a session`() {
        mockMvc.perform(
            post("/users/me/password").contentType(MediaType.APPLICATION_JSON)
                .content("""{"currentPassword":"Actual123","newPassword":"Nueva1234"}""")
        ).andExpect(status().isUnauthorized)
    }
}
