package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.models.EmailTemplate
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.any
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.mail.MailSendException
import org.springframework.mail.javamail.JavaMailSender
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

class EmailServiceTest {

    private lateinit var mailSender: JavaMailSender
    private lateinit var service: EmailService

    @BeforeEach
    fun setUp() {
        mailSender = mock(JavaMailSender::class.java)
        // MimeMessage real para poder inspeccionar destinatario, asunto y cuerpo
        `when`(mailSender.createMimeMessage()).thenAnswer { MimeMessage(Session.getInstance(Properties())) }
        service = EmailService(mailSender)
    }

    private fun htmlBody(message: MimeMessage): String {
        message.saveChanges()
        val multipart = message.content as MimeMultipart
        // MimeMessageHelper(multipart=true) anida: mixed -> related -> body
        val related = multipart.getBodyPart(0).content as MimeMultipart
        return related.getBodyPart(0).content as String
    }

    @Test
    fun `sendEmail arma el mensaje con destinatario asunto y cuerpo`() {
        val template = EmailTemplate("Asunto", "<b>Hola</b>", isHtml = true)

        service.sendEmail("doc@harmos.com", template)

        val captor = ArgumentCaptor.forClass(MimeMessage::class.java)
        verify(mailSender).send(captor.capture())
        val msg = captor.value
        assertThat(msg.allRecipients.map { it.toString() }).containsExactly("doc@harmos.com")
        assertThat(msg.subject).isEqualTo("Asunto")
        assertThat(htmlBody(msg)).isEqualTo("<b>Hola</b>")
    }

    @Test
    fun `sendEmail propaga errores del servidor de mail`() {
        doThrow(MailSendException("smtp caído")).`when`(mailSender).send(any(MimeMessage::class.java))

        assertThatThrownBy { service.sendEmail("a@b.com", EmailTemplate("s", "b")) }
            .isInstanceOf(MailSendException::class.java)
    }

    @Test
    fun `sendBatch no hace nada con lista vacia`() {
        service.sendBatch(emptyList(), EmailTemplate("s", "b"))

        verifyNoInteractions(mailSender)
    }

    @Test
    fun `sendBatch manda un unico send con un mensaje por destinatario`() {
        val recipients = listOf("a@x.com", "b@x.com", "c@x.com")

        service.sendBatch(recipients, EmailTemplate("Anuncio", "cuerpo", isHtml = false))

        verify(mailSender, times(3)).createMimeMessage()
        val captor = ArgumentCaptor.forClass(MimeMessage::class.java)
        verify(mailSender).send(captor.capture(), captor.capture(), captor.capture())
        assertThat(captor.allValues.map { it.allRecipients.single().toString() })
            .containsExactlyElementsOf(recipients)
        assertThat(captor.allValues.map { it.subject }).containsOnly("Anuncio")
    }

    @Test
    fun `sendPasswordResetEmail usa el template de reset con el link`() {
        val link = "http://localhost:3000/reset-password?token=abc"

        service.sendPasswordResetEmail("u@x.com", link)

        val captor = ArgumentCaptor.forClass(MimeMessage::class.java)
        verify(mailSender).send(captor.capture())
        assertThat(captor.value.subject).isEqualTo("Restablecer contraseña - Harmos")
        assertThat(htmlBody(captor.value)).contains(link)
    }
}
