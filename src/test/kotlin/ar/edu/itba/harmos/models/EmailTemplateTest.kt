package ar.edu.itba.harmos.models

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class EmailTemplateTest {

    @Test
    fun `passwordReset incluye el link en boton y texto y es HTML`() {
        val t = EmailTemplate.passwordReset("https://app/reset?token=t1")
        assertThat(t.isHtml).isTrue
        assertThat(t.subject).contains("Restablecer")
        assertThat(t.body.split("https://app/reset?token=t1")).hasSize(4)
    }

    @Test
    fun `announcementNotification con todos los campos opcionales`() {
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
    fun `announcementNotification sin opcionales omite especialidades e imagen`() {
        val t = EmailTemplate.announcementNotification("T", "C", "L")
        assertThat(t.body).doesNotContain("Especialidades").doesNotContain("<img").doesNotContain("Publicado")
    }

    @Test
    fun `announcementNotification solo autor no deja prefijo de fecha`() {
        val t = EmailTemplate.announcementNotification("T", "C", "L", author = "Ana")
        assertThat(t.body).contains(" por Ana").doesNotContain("Publicado el")
    }

    /**
     * BUG documentado: el template usa \" dentro de un raw string de Kotlin, así que la barra
     * invertida queda literal en el HTML (style=\"...\"), rompiendo los atributos de <img> y
     * del bloque de especialidades. Este test fija el comportamiento actual para que, cuando
     * se arregle, falle y se actualice.
     */
    @Test
    fun `announcementNotification deja barras invertidas literales en atributos (bug conocido)`() {
        val t = EmailTemplate.announcementNotification("T", "C", "L", specialties = "X", imageUrl = "https://img")
        assertThat(t.body).contains("src=\\\"https://img\\\"")
    }

    @Test
    fun `reportCreated y reportModified incluyen titulo paciente autor y link`() {
        val c = EmailTemplate.reportCreated("Evolución", "Juan Pérez", "Dra. Ana", "https://app/r/1")
        assertThat(c.subject).isEqualTo("Nuevo Reporte: Evolución")
        assertThat(c.body).contains("Juan Pérez").contains("Dra. Ana").contains("https://app/r/1")

        val m = EmailTemplate.reportModified("Evolución", "Juan Pérez", "Dr. Luis", "https://app/r/1")
        assertThat(m.subject).isEqualTo("Reporte Modificado: Evolución")
        assertThat(m.body).contains("modificado por <strong>Dr. Luis</strong>")
        assertThat(m.isHtml).isTrue
    }
}
