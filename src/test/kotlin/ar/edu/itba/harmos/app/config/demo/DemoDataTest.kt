package ar.edu.itba.harmos.app.config.demo

import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.services.ScheduleService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek

class DemoDataTest {

    private val usersByKey = DemoData.users.associateBy { it.key }
    private val patientsByKey = DemoData.patients.associateBy { it.key }
    private val jurors = DemoData.users.filter { it.key.startsWith("jurado") }
    private val therapists = DemoData.users.filter { !it.admin && !it.key.startsWith("jurado") }
    private val nonAdmins = DemoData.users.filter { !it.admin }

    private fun minutes(h: Int, m: Int) = h * 60 + m

    @Test
    fun `specialties are exactly the five agreed names`() {
        assertThat(DemoData.specialties).containsExactly(
            "Terapia Ocupacional", "Fonoaudiología", "Kinesiología", "Psicología", "Psicopedagogía"
        )
    }

    @Test
    fun `emails are unique and use the demo domain`() {
        val emails = DemoData.users.map { it.email }
        assertThat(emails).doesNotHaveDuplicates()
        assertThat(emails).allMatch { it.endsWith("@harmos.example.com") }
        assertThat(DemoData.users.map { it.key }).doesNotHaveDuplicates()
    }

    @Test
    fun `admin1 exists, is admin, has no specialty and password password`() {
        val admin = DemoData.users.single { it.email == "admin1@harmos.example.com" }
        assertThat(admin.admin).isTrue()
        assertThat(admin.specialty).isNull()
        assertThat(admin.password).isEqualTo("password")
        assertThat(DemoData.users.filter { it.admin }).containsExactly(admin)
    }

    @Test
    fun `there are 8 therapists and at least one per specialty`() {
        assertThat(therapists).hasSize(8)
        assertThat(therapists).allMatch { it.password == "password" }
        assertThat(therapists.map { it.specialty }.toSet()).containsExactlyInAnyOrderElementsOf(DemoData.specialties)
    }

    @Test
    fun `there is a Fonoaudiologia therapist keyed coterapeuta`() {
        assertThat(usersByKey.getValue("coterapeuta").specialty).isEqualTo("Fonoaudiología")
    }

    @Test
    fun `three jurors with password harmos2026, DOCTOR, Psicopedagogia`() {
        assertThat(jurors.map { it.email }).containsExactly(
            "jurado1@harmos.example.com", "jurado2@harmos.example.com", "jurado3@harmos.example.com"
        )
        assertThat(jurors).allMatch { it.password == "harmos2026" && !it.admin && it.specialty == "Psicopedagogía" }
    }

    @Test
    fun `about 15 patients covering all five PatientStatus values`() {
        assertThat(DemoData.patients.size).isBetween(14, 16)
        assertThat(DemoData.patients.map { it.status }.toSet()).containsExactlyInAnyOrder(*PatientStatus.values())
        assertThat(DemoData.patients.map { it.key }).doesNotHaveDuplicates()
    }

    @Test
    fun `every patient has 1 to 3 doctors with distinct specialties, all non-admin`() {
        DemoData.patients.forEach { p ->
            assertThat(p.doctorKeys.size).describedAs(p.key).isBetween(1, 3)
            val doctors = p.doctorKeys.map { usersByKey.getValue(it) }
            assertThat(doctors).describedAs(p.key).noneMatch { it.admin }
            assertThat(doctors.map { it.specialty }).describedAs(p.key).doesNotHaveDuplicates()
        }
    }

    @Test
    fun `each juror has 3 to 4 patients and at least 3 schedules`() {
        jurors.forEach { j ->
            assertThat(DemoData.patients.count { j.key in it.doctorKeys }).describedAs(j.key).isBetween(3, 4)
            assertThat(DemoData.schedules.count { it.doctorKey == j.key }).describedAs(j.key).isGreaterThanOrEqualTo(3)
        }
    }

    @Test
    fun `schedules are weekdays within the allowed hours lasting 45 or 60 minutes`() {
        assertThat(DemoData.schedules.size).isBetween(25, 31)
        DemoData.schedules.forEach { s ->
            assertThat(s.day).describedAs("$s").isNotIn(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            val from = minutes(s.hourFrom, s.minuteFrom)
            val to = minutes(s.hourTo, s.minuteTo)
            assertThat(from).describedAs("$s").isGreaterThanOrEqualTo(minutes(ScheduleService.OPENING_HOUR, 0))
            assertThat(to).describedAs("$s").isLessThanOrEqualTo(minutes(ScheduleService.CLOSING_HOUR, 0))
            assertThat(to - from).describedAs("$s").isIn(45, 60)
        }
    }

    @Test
    fun `every schedule links a doctor to a patient assigned to them`() {
        DemoData.schedules.forEach { s ->
            assertThat(patientsByKey.getValue(s.patientKey).doctorKeys).describedAs("$s").contains(s.doctorKey)
        }
    }

    @Test
    fun `no schedule is repeated`() {
        assertThat(DemoData.schedules).doesNotHaveDuplicates()
    }

    @Test
    fun `no doctor has overlapping schedules`() {
        DemoData.schedules.groupBy { it.doctorKey to it.day }.forEach { (key, slots) ->
            val sorted = slots.sortedBy { minutes(it.hourFrom, it.minuteFrom) }
            sorted.zipWithNext().forEach { (a, b) ->
                assertThat(minutes(a.hourTo, a.minuteTo)).describedAs("$key").isLessThanOrEqualTo(minutes(b.hourFrom, b.minuteFrom))
            }
        }
    }

    @Test
    fun `coterapeuta is free on tuesday and thursday from 10 to 12`() {
        DemoData.schedules
            .filter { it.doctorKey == "coterapeuta" && it.day in setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY) }
            .forEach { s ->
                val overlaps = minutes(s.hourFrom, s.minuteFrom) < minutes(12, 0) && minutes(s.hourTo, s.minuteTo) > minutes(10, 0)
                assertThat(overlaps).describedAs("$s").isFalse()
            }
    }

    @Test
    fun `renata aguirre, discharged, still has her thursday 11 turno with carolina ruiz for the delete step`() {
        val renata = DemoData.patients.single { it.firstName == "Renata" && it.lastName == "Aguirre" }
        assertThat(renata.status).isEqualTo(PatientStatus.DISCHARGED)
        val turnos = DemoData.schedules.filter { it.patientKey == renata.key }
        assertThat(turnos.map { listOf(it.day, it.hourFrom, it.hourTo, it.doctorKey) })
            .containsExactly(listOf(DayOfWeek.THURSDAY, 11, 12, "to1"))
    }

    @Test
    fun `announcements are 5 or 6, with image, file, targeted and for all`() {
        val a = DemoData.announcements
        assertThat(a.size).isBetween(5, 6)
        assertThat(a).anyMatch { it.imageResources.isNotEmpty() }
        assertThat(a).anyMatch { it.fileResources.isNotEmpty() }
        assertThat(a).anyMatch { it.specialties.isEmpty() }
        assertThat(a).anyMatch { it.specialties.isNotEmpty() }
        assertThat(a.flatMap { it.specialties }).allMatch { it in DemoData.specialties }
        assertThat(a.map { it.authorKey }).allMatch { usersByKey.getValue(it).admin }
        assertThat(a.map { it.key }).doesNotHaveDuplicates()
    }

    @Test
    fun `reports are about 8, each author assigned to the patient and of the report specialty`() {
        assertThat(DemoData.reports.size).isBetween(7, 9)
        DemoData.reports.forEach { r ->
            val author = usersByKey.getValue(r.authorKey)
            assertThat(patientsByKey.getValue(r.patientKey).doctorKeys).describedAs(r.key).contains(r.authorKey)
            assertThat(author.specialty).describedAs(r.key).isEqualTo(r.specialty)
        }
        assertThat(DemoData.reports.map { it.key }).doesNotHaveDuplicates()
    }

    @Test
    fun `each juror authored at least one report`() {
        jurors.forEach { j -> assertThat(DemoData.reports).describedAs(j.key).anyMatch { it.authorKey == j.key } }
    }

    @Test
    fun `every therapist and juror has 2 to 4 notifications, at least one unread`() {
        nonAdmins.forEach { u ->
            val mine = DemoData.notifications.filter { it.userKey == u.key }
            assertThat(mine.size).describedAs(u.key).isBetween(2, 4)
            assertThat(mine).describedAs(u.key).anyMatch { !it.read }
        }
    }

    @Test
    fun `notification references point to existing announcements and reports`() {
        val announcementKeys = DemoData.announcements.map { it.key }.toSet()
        val reportKeys = DemoData.reports.map { it.key }.toSet()
        DemoData.notifications.forEach { n ->
            assertThat(usersByKey).containsKey(n.userKey)
            n.announcementKey?.let { assertThat(announcementKeys).contains(it) }
            n.reportKey?.let { assertThat(reportKeys).contains(it) }
        }
    }

    @Test
    fun `every resource path exists on the classpath`() {
        val paths = DemoData.announcements.flatMap { it.imageResources + it.fileResources } + DemoData.reports.map { it.fileResource }
        assertThat(paths).isNotEmpty()
        paths.forEach { assertThat(javaClass.classLoader.getResource(it)).describedAs(it).isNotNull() }
    }
}
