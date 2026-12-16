package ar.edu.itba.harmos.models

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class EmailTemplateTest {
    @Test
    fun `passwordReset includes the link in the button and text and is HTML`() {
        val t = EmailTemplate.passwordReset("https://app/reset?token=t1")
        assertThat(t.isHtml).isTrue
        assertThat(t.subject).contains("Restablecer")
        assertThat(t.body.split("https://app/reset?token=t1")).hasSize(4)
    }

    @Test
    fun `announcementNotification with every optional field`() {
        val t = EmailTemplate.announcementNotification(
            "Reunión", "Contenido", "https://app/a/1",
            author = "Dra. Pérez", date = "01/12/2026", specialties = "Kinesiología", imageUrl = "https://img/1.png"
        )
        assertThat(t.subject).isEqualTo("Nuevo anuncio: Reunión")
        assertThat(t.body)
            .contains("Publicado el 01/12/2026 por Dra. Pérez")
            .contains("Kinesiología")
            .contains("https://img/1.png")
            .contains("https://app/a/1")
    }

    @Test
    fun `announcementNotification without optional fields omits specialties and image`() {
        val t = EmailTemplate.announcementNotification("T", "C", "L")
        assertThat(t.body).doesNotContain("Especialidades").doesNotContain("<img").doesNotContain("Publicado")
    }

    @Test
    fun `announcementNotification with only an author has no date prefix`() {
        val t = EmailTemplate.announcementNotification("T", "C", "L", author = "Ana")
        assertThat(t.body).contains(" por Ana").doesNotContain("Publicado el")
    }

    @Test
    fun `announcementNotification styles the specialties and image without stray backslashes`() {
        val t = EmailTemplate.announcementNotification("T", "C", "L", specialties = "X", imageUrl = "https://img")
        assertThat(t.body)
            .contains("""<div style="font-size: 15px; color: #666; margin-bottom: 12px;"><strong>Especialidades:</strong> X</div>""")
            .contains("""src="https://img" alt="Imagen del anuncio" style="width:100%;""")
            .doesNotContain("\\")
    }

    @Test
    fun `reportCreated and reportModified include title, patient, author and link`() {
        val c = EmailTemplate.reportCreated("Evolución", "Juan Pérez", "Dra. Ana", "https://app/r/1")
        assertThat(c.subject).isEqualTo("Nuevo informe: Evolución")
        assertThat(c.body).contains("Juan Pérez").contains("Dra. Ana").contains("https://app/r/1")

        val m = EmailTemplate.reportModified("Evolución", "Juan Pérez", "Dr. Luis", "https://app/r/1")
        assertThat(m.subject).isEqualTo("Informe modificado: Evolución")
        assertThat(m.body).contains("modificado por <strong>Dr. Luis</strong>")
        assertThat(m.isHtml).isTrue
        assertThat(c.body + m.body).doesNotContainIgnoringCase("reporte")
    }
}
