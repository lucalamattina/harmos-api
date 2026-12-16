package ar.edu.itba.harmos.security

import ar.edu.itba.harmos.common.constants.SecurityConstants.AUTHENTICATE_URL
import ar.edu.itba.harmos.common.constants.SecurityConstants.EXPIRATION_TIME
import ar.edu.itba.harmos.common.constants.SecurityConstants.KEY
import ar.edu.itba.harmos.dtos.responses.TokenResponse
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.services.AppUserService
import com.fasterxml.jackson.databind.ObjectMapper
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.security.Keys
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.AuthenticationServiceException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.userdetails.User
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import java.io.IOException
import java.util.*
import javax.servlet.FilterChain
import javax.servlet.ServletException
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse
import kotlin.collections.ArrayList


private class InvalidLoginRequestException(message: String, cause: Throwable? = null) :
    AuthenticationException(message, cause)

class AuthenticationFilter(
    private val authenticationManager: AuthenticationManager,
    private val appUserService: AppUserService
) : UsernamePasswordAuthenticationFilter() {

    init {
        this.setFilterProcessesUrl(AUTHENTICATE_URL)
    }

    @Throws(AuthenticationException::class)
    override fun attemptAuthentication(
        req: HttpServletRequest,
        res: HttpServletResponse?
    ): Authentication {
        return try {
            val appUser: AppUser =
                ObjectMapper().readValue(req.inputStream, AppUser::class.java)
            
            if (appUser.email.isBlank() || appUser.password.isBlank()) {
                throw InvalidLoginRequestException("Completá el email y la contraseña.")
            }
            
            authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken(
                    appUser.email,
                    appUser.password,
                    ArrayList()
                )
            )
        } catch (e: IOException) {
            throw InvalidLoginRequestException("El pedido de inicio de sesión no es válido.", e)
        } catch (e: AuthenticationException) {
            throw e
        } catch (e: Exception) {
            throw AuthenticationServiceException("Authentication failed", e)
        }
    }

    @Throws(IOException::class, ServletException::class)
    override fun successfulAuthentication(
        req: HttpServletRequest?, res: HttpServletResponse, chain: FilterChain?,
        auth: Authentication
    ) {
        val exp = Date(System.currentTimeMillis() + EXPIRATION_TIME)
        val key = Keys.hmacShaKeyFor(KEY.toByteArray())
        val email = (auth.principal as User).username
        val appUser = appUserService.getAppUserByEmail(email) ?: throw RuntimeException("User not found")
        // Fetch role names inside a @Transactional boundary to avoid
        // LazyInitializationException on the LAZY AppUser.roles collection
        // when this filter runs outside the persistence context.
        val roleNames = appUserService.getRoleNamesByEmail(email) ?: emptyList()

        val claims = Jwts.claims().setSubject(appUser.id.toString())
        claims["email"] = email
        claims["roles"] = roleNames
        
        val token = Jwts.builder()
            .setClaims(claims)
            .signWith(key, SignatureAlgorithm.HS512)
            .setExpiration(exp)
            .compact()
            
        res.addHeader("token", token)
        val tokenResponse = TokenResponse(token, email)
        res.status = HttpStatus.OK.value()
        val json = ObjectMapper().writeValueAsString(tokenResponse)
        res.writer.write(json)
        res.contentType = "application/json"
        res.flushBuffer()
    }

    @Throws(IOException::class, ServletException::class)
    override fun unsuccessfulAuthentication(
        request: HttpServletRequest,
        response: HttpServletResponse,
        failed: AuthenticationException
    ) {
        response.status = HttpServletResponse.SC_UNAUTHORIZED
        response.contentType = "application/json"
        response.characterEncoding = "UTF-8"
        val message = when (failed) {
            is InvalidLoginRequestException -> failed.message
            is AuthenticationServiceException -> "No se pudo iniciar sesión. Probá de nuevo en unos minutos."
            else -> "Usuario o contraseña incorrecta"
        }
        response.writer.write(ObjectMapper().writeValueAsString(mapOf("error" to message)))
    }
}