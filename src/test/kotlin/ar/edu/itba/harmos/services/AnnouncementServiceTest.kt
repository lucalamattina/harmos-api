package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateAnnouncementRequest
import ar.edu.itba.harmos.dtos.requests.EditAnnouncementRequest
import ar.edu.itba.harmos.models.Announcement
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.persistence.AnnouncementRepository
import ar.edu.itba.harmos.testutil.Fixtures
import ar.edu.itba.harmos.testutil.captor
import ar.edu.itba.harmos.testutil.captureK
import ar.edu.itba.harmos.testutil.listCaptor
import ar.edu.itba.harmos.testutil.mAny
import ar.edu.itba.harmos.testutil.mEq
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.anyList
import org.mockito.Mockito.anyString
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import java.util.Optional

class AnnouncementServiceTest {
    private lateinit var repo: AnnouncementRepository
    private lateinit var specialtyService: SpecialtyService
    private lateinit var asyncNotificationService: AsyncNotificationService
    private lateinit var cloudinaryService: CloudinaryService
    private lateinit var service: AnnouncementService

    private val kine = Fixtures.specialty(1, "Kinesiología")
    private val fono = Fixtures.specialty(2, "Fonoaudiología")
    private val author = Fixtures.doctor()

    @BeforeEach
    fun setUp() {
        repo = mock(AnnouncementRepository::class.java)
        specialtyService = mock(SpecialtyService::class.java)
        asyncNotificationService = mock(AsyncNotificationService::class.java)
        cloudinaryService = mock(CloudinaryService::class.java)
        service = AnnouncementService(repo, specialtyService, asyncNotificationService, cloudinaryService)
        `when`(repo.save(mAny<Announcement>())).thenAnswer { it.arguments[0] }
    }

    @Test
    fun `createAnnouncement keeps only existing specialties and notifies`() {
        `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine, fono))
        `when`(specialtyService.getSpecialtyByName("Kinesiología")).thenReturn(kine)
        `when`(specialtyService.getSpecialtyByName("Inexistente")).thenReturn(null)

        val saved = service.createAnnouncement(
            CreateAnnouncementRequest("Hola", "Texto", listOf("Kinesiología", "Inexistente")), author
        )!!

        assertThat(saved.title).isEqualTo("Hola")
        assertThat(saved.specialties).containsExactly(kine)
        assertThat(saved.createdBy).isEqualTo(author)
        val specialtiesCaptor = listCaptor<Specialty>()
        verify(asyncNotificationService).processAnnouncementNotificationsAsync(
            mAny(), specialtiesCaptor.captureK(), mAny()
        )
        assertThat(specialtiesCaptor.value).containsExactly(kine)
    }

    @Test
    fun `createAnnouncement for everyone is stored without specialties and notifies all of them`() {
        `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine, fono))
        `when`(specialtyService.getSpecialtyByName("Kinesiología")).thenReturn(kine)
        `when`(specialtyService.getSpecialtyByName("Fonoaudiología")).thenReturn(fono)

        listOf(emptyList(), listOf("Kinesiología", "Fonoaudiología")).forEach { names ->
            val saved = service.createAnnouncement(CreateAnnouncementRequest("Hola", "Texto", names), author)!!
            assertThat(saved.specialties).isEmpty()
        }

        val notified = listCaptor<Specialty>()
        verify(asyncNotificationService, times(2)).processAnnouncementNotificationsAsync(mAny(), notified.captureK(), mAny())
        notified.allValues.forEach { assertThat(it).containsExactlyInAnyOrder(kine, fono) }
    }

    @Test
    fun `searchAnnouncementsByPage without filter uses findAll sorted by date desc`() {
        `when`(repo.findAll(mAny<Pageable>())).thenReturn(PageImpl(listOf(Fixtures.announcement())))

        val page = service.searchAnnouncementsByPage(2, 5, null)

        assertThat(page.content).hasSize(1)
        val pageable = captor<Pageable>()
        verify(repo).findAll(pageable.captureK())
        assertThat(pageable.value.pageNumber).isEqualTo(2)
        assertThat(pageable.value.pageSize).isEqualTo(5)
        assertThat(pageable.value.sort.getOrderFor("date")!!.direction).isEqualTo(Sort.Direction.DESC)
        verify(repo, never()).findBySpecialtiesIn(anyList(), mAny())
    }

    @Test
    fun `searchAnnouncementsByPage with specialties filters by them`() {
        `when`(repo.findBySpecialtiesIn(anyList(), mAny())).thenReturn(PageImpl(emptyList()))

        service.searchAnnouncementsByPage(0, 10, listOf("Kinesiología"))

        verify(repo).findBySpecialtiesIn(ar.edu.itba.harmos.testutil.mEq(listOf("Kinesiología")), mAny())
    }

    @Test
    fun `searchAnnouncementsVisibleTo lets an admin see everything and use the filter`() {
        `when`(repo.findAll(mAny<Pageable>())).thenReturn(PageImpl(listOf(Fixtures.announcement())))

        assertThat(service.searchAnnouncementsVisibleTo(Fixtures.admin(), 0, 10, null).content).hasSize(1)
        service.searchAnnouncementsVisibleTo(Fixtures.admin(), 0, 10, listOf("Fonoaudiología"))

        verify(repo).findBySpecialtiesIn(mEq(listOf("Fonoaudiología")), mAny())
    }

    @Test
    fun `searchAnnouncementsVisibleTo restricts a doctor to their specialty plus general ones and ignores the requested filter`() {
        val doctor = Fixtures.doctor(20, specialty = kine)
        `when`(repo.findVisibleToSpecialty(anyString(), mAny())).thenReturn(PageImpl(emptyList()))

        service.searchAnnouncementsVisibleTo(doctor, 1, 5, listOf("Fonoaudiología"))

        val pageable = captor<Pageable>()
        verify(repo).findVisibleToSpecialty(mEq("Kinesiología"), pageable.captureK())
        assertThat(pageable.value.pageNumber).isEqualTo(1)
        assertThat(pageable.value.sort.getOrderFor("date")!!.direction).isEqualTo(Sort.Direction.DESC)
        verify(repo, never()).findAll(mAny<Pageable>())
        verify(repo, never()).findBySpecialtiesIn(anyList(), mAny())
    }

    @Test
    fun `searchAnnouncementsVisibleTo shows only general announcements to a doctor without specialty`() {
        `when`(repo.findForAllSpecialties(mAny())).thenReturn(PageImpl(listOf(Fixtures.announcement())))

        val page = service.searchAnnouncementsVisibleTo(Fixtures.doctor(21), 0, 10, listOf("Kinesiología"))

        assertThat(page.content).hasSize(1)
        verify(repo, never()).findAll(mAny<Pageable>())
        verify(repo, never()).findBySpecialtiesIn(anyList(), mAny())
    }

    @Test
    fun `canView allows admins, doctors of a targeted specialty, and everyone for general announcements`() {
        `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine, fono))
        val targeted = Fixtures.announcement(specialties = mutableSetOf(kine))
        val general = Fixtures.announcement(specialties = mutableSetOf(kine, fono))

        assertThat(service.canView(Fixtures.admin(), targeted)).isTrue()
        assertThat(service.canView(Fixtures.doctor(20, specialty = kine), targeted)).isTrue()
        assertThat(service.canView(Fixtures.doctor(21, specialty = fono), targeted)).isFalse()
        assertThat(service.canView(Fixtures.doctor(22), targeted)).isFalse()
        assertThat(service.canView(Fixtures.doctor(21, specialty = fono), general)).isTrue()
        assertThat(service.canView(Fixtures.doctor(22), general)).isTrue()
        assertThat(service.canView(Fixtures.doctor(21, specialty = fono), Fixtures.announcement(specialties = mutableSetOf()))).isTrue()
    }

    @Test
    fun `searchAnnouncementsByCreatedByAndPage returns the page content`() {
        val a = Fixtures.announcement(createdBy = author)
        `when`(repo.findByCreatedBy(mAny(), mAny())).thenReturn(PageImpl(listOf(a)))

        assertThat(service.searchAnnouncementsByCreatedByAndPage(author, 0, 10)).containsExactly(a)
    }

    @Test
    fun `getAnnouncementById returns null when missing`() {
        `when`(repo.findById(9L)).thenReturn(Optional.empty())
        assertThat(service.getAnnouncementById(9L)).isNull()
    }

    @Test
    fun `updateAnnouncement changes only the fields sent`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))

        val updated = service.updateAnnouncement(5L, EditAnnouncementRequest(title = "Nuevo", content = null))

        assertThat(updated.title).isEqualTo("Nuevo")
        assertThat(updated.content).isEqualTo("Contenido")
        assertThat(updated.specialties).containsExactly(kine)
    }

    @Test
    fun `updateAnnouncement replaces specialties when some exist`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))
        `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine, fono))
        `when`(specialtyService.getSpecialtyByName("Fonoaudiología")).thenReturn(fono)

        val updated = service.updateAnnouncement(5L, EditAnnouncementRequest(null, "c2", listOf("Fonoaudiología")))

        assertThat(updated.specialties).containsExactly(fono)
        assertThat(updated.content).isEqualTo("c2")
    }

    @Test
    fun `updateAnnouncement for everyone is stored without specialties`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))
        `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine, fono))
        `when`(specialtyService.getSpecialtyByName("Kinesiología")).thenReturn(kine)
        `when`(specialtyService.getSpecialtyByName("Fonoaudiología")).thenReturn(fono)

        listOf(emptyList(), listOf("Kinesiología", "Fonoaudiología")).forEach { names ->
            existing.specialties.add(kine)
            assertThat(service.updateAnnouncement(5L, EditAnnouncementRequest(null, null, names)).specialties).isEmpty()
        }
    }

    @Test
    fun `updateAnnouncement ignores specialties when none exist`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))

        val updated = service.updateAnnouncement(5L, EditAnnouncementRequest(null, null, listOf("Nada")))

        assertThat(updated.specialties).containsExactly(kine)
    }

    @Test
    fun `updateAnnouncement throws when missing`() {
        `when`(repo.findById(5L)).thenReturn(Optional.empty())

        assertThatThrownBy { service.updateAnnouncement(5L, EditAnnouncementRequest("t", null)) }
            .isInstanceOf(RuntimeException::class.java)
            .hasMessageContaining("id 5")
    }

    @Test
    fun `deleteAnnouncement returns false when missing and deletes nothing`() {
        `when`(repo.findById(5L)).thenReturn(Optional.empty())

        assertThat(service.deleteAnnouncement(5L)).isFalse
        verify(repo, never()).deleteById(5L)
    }

    @Test
    fun `deleteAnnouncement deletes images and files from Cloudinary and then the announcement`() {
        val a = Fixtures.announcement(images = mutableListOf("img1", "img2"), files = mutableListOf("doc1"))
        `when`(repo.findById(5L)).thenReturn(Optional.of(a))
        `when`(cloudinaryService.deleteByUrl("img1")).thenReturn(true)
        `when`(cloudinaryService.deleteByUrl("img2")).thenReturn(false)
        `when`(cloudinaryService.deleteByUrl("doc1")).thenReturn(true)

        assertThat(service.deleteAnnouncement(5L)).isTrue

        verify(cloudinaryService).deleteByUrl("img1")
        verify(cloudinaryService).deleteByUrl("img2")
        verify(cloudinaryService).deleteByUrl("doc1")
        verify(repo).deleteById(5L)
    }

    @Test
    fun `deleteAnnouncement continues even if Cloudinary fails`() {
        val a = Fixtures.announcement(images = mutableListOf("img"), files = mutableListOf("doc"))
        `when`(repo.findById(5L)).thenReturn(Optional.of(a))
        `when`(cloudinaryService.deleteByUrl("img")).thenThrow(RuntimeException("cloudinary down"))
        `when`(cloudinaryService.deleteByUrl("doc")).thenThrow(RuntimeException("cloudinary down"))

        assertThat(service.deleteAnnouncement(5L)).isTrue
        verify(repo).deleteById(5L)
    }

    @Test
    fun `deleteAnnouncement returns false when the database fails`() {
        `when`(repo.findById(5L)).thenReturn(Optional.of(Fixtures.announcement()))
        doThrow(RuntimeException("db")).`when`(repo).deleteById(5L)

        assertThat(service.deleteAnnouncement(5L)).isFalse
    }

    @Test
    fun `updateAnnouncementFiles persists the announcement`() {
        val a = Fixtures.announcement(images = mutableListOf("x"))
        assertThat(service.updateAnnouncementFiles(a)).isSameAs(a)
        verify(repo).save(a)
    }
}
