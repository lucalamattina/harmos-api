package ar.edu.itba.harmos.app.config.demo

import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.PatientStatus.ACTIVE
import ar.edu.itba.harmos.models.PatientStatus.DISCHARGED
import ar.edu.itba.harmos.models.PatientStatus.INACTIVE
import ar.edu.itba.harmos.models.PatientStatus.PENDING
import ar.edu.itba.harmos.models.PatientStatus.REFERRED
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

data class DemoUser(val key: String, val email: String, val password: String, val firstName: String,
                    val lastName: String, val phone: String, val specialty: String?, val admin: Boolean)

data class DemoPatient(val key: String, val firstName: String, val lastName: String, val phone: String,
                       val status: PatientStatus, val doctorKeys: List<String>)

data class DemoSchedule(val day: DayOfWeek, val hourFrom: Int, val minuteFrom: Int, val hourTo: Int,
                        val minuteTo: Int, val doctorKey: String, val patientKey: String)

data class DemoAnnouncement(val key: String, val title: String, val content: String, val daysAgo: Long,
                            val authorKey: String, val specialties: List<String>,
                            val imageResources: List<String>, val fileResources: List<String>)

data class DemoReport(val key: String, val title: String, val patientKey: String, val authorKey: String,
                      val specialty: String, val daysAgo: Long, val fileResource: String)

data class DemoNotification(val userKey: String, val message: String, val read: Boolean, val daysAgo: Long,
                            val announcementKey: String? = null, val reportKey: String? = null)

/**
 * Datos fijos para la demo de la defensa de tesis. Todos los nombres son inventados.
 * Ver docs/superpowers/specs/2026-12-05-demo-defensa-design.md, sección 7.
 */
object DemoData {

    private const val TO = "Terapia Ocupacional"
    private const val FONO = "Fonoaudiología"
    private const val KINE = "Kinesiología"
    private const val PSICO = "Psicología"
    private const val PSP = "Psicopedagogía"

    private const val DOMAIN = "@harmos.example.com"

    val specialties: List<String> = listOf(TO, FONO, KINE, PSICO, PSP)

    private fun staff(key: String, email: String, first: String, last: String, phone: String, specialty: String) =
        DemoUser(key, email + DOMAIN, "password", first, last, phone, specialty, admin = false)

    private fun juror(n: Int, phone: String) =
        DemoUser("jurado$n", "jurado$n$DOMAIN", "harmos2026", "Jurado", "$n", phone, PSP, admin = false)

    val users: List<DemoUser> = listOf(
        DemoUser("admin1", "admin1$DOMAIN", "password", "Laura", "Méndez", "11-4802-3391", null, admin = true),
        staff("to1", "carolina.ruiz", "Carolina", "Ruiz", "11-5523-1876", TO),
        staff("to2", "martin.herrera", "Martín", "Herrera", "11-6241-0937", TO),
        staff("coterapeuta", "sofia.bianchi", "Sofía", "Bianchi", "11-4377-5520", FONO),
        staff("fono2", "lucia.fernandez", "Lucía", "Fernández", "11-3098-6612", FONO),
        staff("kine1", "diego.sosa", "Diego", "Sosa", "11-5874-2209", KINE),
        staff("psico1", "valeria.romero", "Valeria", "Romero", "11-6650-4183", PSICO),
        staff("psico2", "nicolas.acosta", "Nicolás", "Acosta", "11-4129-7745", PSICO),
        staff("psp1", "florencia.castro", "Florencia", "Castro", "11-5312-8094", PSP),
        juror(1, "11-4000-0001"),
        juror(2, "11-4000-0002"),
        juror(3, "11-4000-0003"),
    )

    val patients: List<DemoPatient> = listOf(
        DemoPatient("p1", "Tomás", "Benítez", "11-4455-1023", ACTIVE, listOf("jurado1", "coterapeuta", "to1")),
        DemoPatient("p2", "Valentina", "Ortiz", "11-5566-2034", ACTIVE, listOf("jurado1", "psico1")),
        DemoPatient("p3", "Mateo", "Suárez", "11-6677-3045", PENDING, listOf("jurado1", "kine1")),
        DemoPatient("p4", "Emma", "Molina", "11-4788-4056", ACTIVE, listOf("jurado2", "fono2", "to2")),
        DemoPatient("p5", "Benicio", "Rojas", "11-5899-5067", ACTIVE, listOf("jurado2", "psico2")),
        DemoPatient("p6", "Catalina", "Giménez", "11-6900-6078", DISCHARGED, listOf("jurado2", "coterapeuta")),
        DemoPatient("p7", "Felipe", "Domínguez", "11-4011-7089", ACTIVE, listOf("jurado3", "kine1", "psico1")),
        DemoPatient("p8", "Isabella", "Vera", "11-5122-8090", ACTIVE, listOf("jurado3", "to1")),
        DemoPatient("p9", "Joaquín", "Pereyra", "11-6233-9001", REFERRED, listOf("jurado3", "fono2")),
        DemoPatient("p10", "Martina", "Luna", "11-4344-0112", ACTIVE, listOf("psp1", "coterapeuta", "psico2")),
        DemoPatient("p11", "Bautista", "Ríos", "11-5455-1223", PENDING, listOf("psp1", "to2")),
        DemoPatient("p12", "Olivia", "Cabrera", "11-6566-2334", ACTIVE, listOf("kine1", "coterapeuta")),
        DemoPatient("p13", "Lorenzo", "Paz", "11-4677-3445", INACTIVE, listOf("psico1")),
        DemoPatient("p14", "Renata", "Aguirre", "11-5788-4556", DISCHARGED, listOf("to1", "fono2")),
        DemoPatient("p15", "Santino", "Ibarra", "11-6899-5667", ACTIVE, listOf("psico2", "kine1", "to2")),
    )

    private fun hour(day: DayOfWeek, from: Int, doctor: String, patient: String) =
        DemoSchedule(day, from, 0, from + 1, 0, doctor, patient)

    private fun session45(day: DayOfWeek, from: Int, doctor: String, patient: String) =
        DemoSchedule(day, from, 0, from, 45, doctor, patient)

    val schedules: List<DemoSchedule> = listOf(
        hour(MONDAY, 9, "jurado1", "p1"),
        hour(WEDNESDAY, 9, "jurado1", "p2"),
        hour(FRIDAY, 10, "jurado1", "p3"),
        hour(MONDAY, 14, "jurado2", "p4"),
        hour(TUESDAY, 15, "jurado2", "p5"),
        hour(THURSDAY, 14, "jurado2", "p4"),
        hour(TUESDAY, 9, "jurado3", "p7"),
        hour(WEDNESDAY, 11, "jurado3", "p8"),
        hour(FRIDAY, 15, "jurado3", "p7"),
        // La coterapeuta queda libre martes y jueves de 10 a 12 para el paso 4 del guion.
        session45(MONDAY, 10, "coterapeuta", "p1"),
        session45(WEDNESDAY, 14, "coterapeuta", "p10"),
        session45(FRIDAY, 9, "coterapeuta", "p12"),
        session45(MONDAY, 16, "coterapeuta", "p12"),
        hour(MONDAY, 11, "to1", "p1"),
        hour(THURSDAY, 10, "to1", "p8"),
        // Renata ya fue dada de alta pero su turno sigue en la agenda: en el guion la directora lo borra.
        hour(THURSDAY, 11, "to1", "p14"),
        hour(TUESDAY, 10, "to2", "p4"),
        hour(WEDNESDAY, 16, "to2", "p11"),
        hour(FRIDAY, 11, "to2", "p15"),
        session45(MONDAY, 15, "fono2", "p4"),
        session45(THURSDAY, 16, "fono2", "p4"),
        hour(TUESDAY, 11, "kine1", "p3"),
        hour(WEDNESDAY, 10, "kine1", "p7"),
        hour(THURSDAY, 12, "kine1", "p12"),
        hour(MONDAY, 17, "psico1", "p2"),
        hour(THURSDAY, 9, "psico1", "p7"),
        hour(TUESDAY, 14, "psico2", "p5"),
        hour(WEDNESDAY, 15, "psico2", "p10"),
        hour(FRIDAY, 16, "psico2", "p15"),
        hour(MONDAY, 12, "psp1", "p10"),
        hour(THURSDAY, 15, "psp1", "p11"),
    )

    private const val ANUNCIOS = "demo/anuncios"
    private const val INFORMES = "demo/informes"

    val announcements: List<DemoAnnouncement> = listOf(
        DemoAnnouncement(
            "a1", "Reunión de equipo interdisciplinario de diciembre",
            "El próximo jueves a las 18 h nos reunimos en el salón de la sede para revisar los casos del " +
                "trimestre y organizar las vacaciones de verano. La reunión es presencial y también se podrá seguir " +
                "por videollamada. Por favor confirmen su asistencia respondiendo a este anuncio con su coordinadora.",
            2, "admin1", emptyList(), emptyList(), emptyList()
        ),
        DemoAnnouncement(
            "a2", "Capacitación: abordaje sensorial en niños con TEA",
            "Invitamos a los equipos de Terapia Ocupacional y Fonoaudiología a la capacitación interna sobre " +
                "integración sensorial y comunicación aumentativa. Adjuntamos el programa y la bibliografía sugerida. " +
                "Los cupos son limitados: anótense antes del viernes.",
            5, "admin1", listOf(TO, FONO),
            listOf("$ANUNCIOS/capacitacion-sensorial.png"), listOf("$ANUNCIOS/programa-capacitacion.pdf")
        ),
        DemoAnnouncement(
            "a3", "Cambio de horario de la sede durante enero",
            "Durante enero la sede atenderá de lunes a viernes de 9 a 17 h. Las sesiones fuera de ese horario se " +
                "reprogramarán en conjunto con cada familia. En la imagen adjunta está el detalle por semana.",
            9, "admin1", emptyList(), listOf("$ANUNCIOS/horario-enero.png"), emptyList()
        ),
        DemoAnnouncement(
            "a4", "Recordatorio: entrega de informes trimestrales a obras sociales",
            "Les recordamos que los informes trimestrales de octubre a diciembre deben estar cargados en Harmos " +
                "antes del 20 de diciembre para poder enviarlos a las obras sociales en término. Adjuntamos el " +
                "instructivo con el formato requerido por cada prestadora.",
            12, "admin1", emptyList(), emptyList(), listOf("$ANUNCIOS/instructivo-informes.pdf")
        ),
        DemoAnnouncement(
            "a5", "Nuevo protocolo de admisión de pacientes",
            "A partir de este mes, las entrevistas de admisión las realizan en conjunto un profesional de " +
                "Psicología y uno de Psicopedagogía. En el documento adjunto está el circuito completo y los " +
                "formularios a completar.",
            18, "admin1", listOf(PSICO, PSP), emptyList(), listOf("$ANUNCIOS/protocolo-admision.pdf")
        ),
        DemoAnnouncement(
            "a6", "Jornada de juego inclusivo en la plaza del barrio",
            "El sábado 14 organizamos junto a la municipalidad una jornada de juego inclusivo. Buscamos " +
                "profesionales de Kinesiología y Terapia Ocupacional que quieran coordinar alguna de las estaciones.",
            25, "admin1", listOf(KINE, TO), listOf("$ANUNCIOS/jornada-juego.png"), emptyList()
        ),
    )

    val reports: List<DemoReport> = listOf(
        DemoReport("r1", "Informe trimestral — Psicopedagogía — Oct 2026", "p1", "jurado1", PSP, 20,
            "$INFORMES/informe-psicopedagogia-benitez.pdf"),
        DemoReport("r2", "Informe trimestral — Fonoaudiología — Oct 2026", "p1", "coterapeuta", FONO, 18,
            "$INFORMES/informe-fonoaudiologia-benitez.docx"),
        DemoReport("r3", "Evaluación inicial — Psicopedagogía", "p4", "jurado2", PSP, 15,
            "$INFORMES/evaluacion-psicopedagogia-molina.pdf"),
        DemoReport("r4", "Informe de evolución — Terapia Ocupacional", "p4", "to2", TO, 11,
            "$INFORMES/evolucion-to-molina.docx"),
        DemoReport("r5", "Informe trimestral — Psicopedagogía — Oct 2026", "p7", "jurado3", PSP, 22,
            "$INFORMES/informe-psicopedagogia-dominguez.pdf"),
        DemoReport("r6", "Informe de evolución — Kinesiología", "p7", "kine1", KINE, 8,
            "$INFORMES/evolucion-kinesiologia-dominguez.pdf"),
        DemoReport("r7", "Informe de alta — Fonoaudiología", "p6", "coterapeuta", FONO, 30,
            "$INFORMES/alta-fonoaudiologia-gimenez.docx"),
        DemoReport("r8", "Informe trimestral — Psicología — Oct 2026", "p10", "psico2", PSICO, 6,
            "$INFORMES/informe-psicologia-luna.pdf"),
    )

    val notifications: List<DemoNotification> = buildNotifications()

    /**
     * Por cada terapeuta y juez: bienvenida (leída), el anuncio general más reciente (sin leer),
     * el anuncio dirigido más reciente de su especialidad (leído) y el informe más reciente de
     * un colega sobre uno de sus pacientes (sin leer). Mismos textos que genera la aplicación.
     */
    private fun buildNotifications(): List<DemoNotification> {
        val byKey = users.associateBy { it.key }
        val latestGeneral = announcements.filter { it.specialties.isEmpty() }.minByOrNull { it.daysAgo }!!
        return users.filter { !it.admin }.flatMap { user ->
            val list = mutableListOf(
                DemoNotification(user.key, "¡Bienvenido/a a Harmos! Ya podés consultar tu agenda, tus pacientes y los informes.",
                    read = true, daysAgo = 30),
                DemoNotification(user.key, "Nuevo anuncio: ${latestGeneral.title}", read = false,
                    daysAgo = latestGeneral.daysAgo, announcementKey = latestGeneral.key),
            )
            announcements.filter { user.specialty in it.specialties }.minByOrNull { it.daysAgo }?.let { a ->
                list += DemoNotification(user.key, "Nuevo anuncio: ${a.title}", read = true, daysAgo = a.daysAgo, announcementKey = a.key)
            }
            reports
                .filter { r -> r.authorKey != user.key && patients.first { it.key == r.patientKey }.doctorKeys.contains(user.key) }
                .minByOrNull { it.daysAgo }
                ?.let { r ->
                    val author = byKey.getValue(r.authorKey)
                    val patient = patients.first { it.key == r.patientKey }
                    list += DemoNotification(user.key,
                        "Se ha creado un nuevo reporte por ${author.firstName} ${author.lastName} para tu paciente " +
                            "${patient.firstName} ${patient.lastName}: ${r.title}",
                        read = false, daysAgo = r.daysAgo, reportKey = r.key)
                }
            list
        }
    }
}
