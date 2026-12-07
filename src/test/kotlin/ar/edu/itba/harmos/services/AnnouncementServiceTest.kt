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
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.anyList
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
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

    // ───────────── create ─────────────

    @Test
    fun `createAnnouncement usa solo las especialidades que existen y notifica`() {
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
    fun `createAnnouncement sin especialidades validas se dirige a todas`() {
        `when`(specialtyService.getAllSpecialties()).thenReturn(listOf(kine, fono))

        val saved = service.createAnnouncement(CreateAnnouncementRequest("Hola", "Texto"), author)!!

        assertThat(saved.specialties).containsExactlyInAnyOrder(kine, fono)
    }

    // ───────────── búsquedas ─────────────

    @Test
    fun `searchAnnouncementsByPage sin filtro usa findAll ordenado por fecha desc`() {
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
    fun `searchAnnouncementsByPage con especialidades filtra por ellas`() {
        `when`(repo.findBySpecialtiesIn(anyList(), mAny())).thenReturn(PageImpl(emptyList()))

        service.searchAnnouncementsByPage(0, 10, listOf("Kinesiología"))

        verify(repo).findBySpecialtiesIn(ar.edu.itba.harmos.testutil.mEq(listOf("Kinesiología")), mAny())
    }

    @Test
    fun `searchAnnouncementsByCreatedByAndPage devuelve el contenido de la pagina`() {
        val a = Fixtures.announcement(createdBy = author)
        `when`(repo.findByCreatedBy(mAny(), mAny())).thenReturn(PageImpl(listOf(a)))

        assertThat(service.searchAnnouncementsByCreatedByAndPage(author, 0, 10)).containsExactly(a)
    }

    @Test
    fun `getAnnouncementById devuelve null si no existe`() {
        `when`(repo.findById(9L)).thenReturn(Optional.empty())
        assertThat(service.getAnnouncementById(9L)).isNull()
    }

    // ───────────── update ─────────────

    @Test
    fun `updateAnnouncement cambia solo los campos enviados`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))

        val updated = service.updateAnnouncement(5L, EditAnnouncementRequest(title = "Nuevo", content = null))

        assertThat(updated.title).isEqualTo("Nuevo")
        assertThat(updated.content).isEqualTo("Contenido")
        assertThat(updated.specialties).containsExactly(kine)
    }

    @Test
    fun `updateAnnouncement reemplaza especialidades cuando alguna existe`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))
        `when`(specialtyService.getSpecialtyByName("Fonoaudiología")).thenReturn(fono)

        val updated = service.updateAnnouncement(5L, EditAnnouncementRequest(null, "c2", listOf("Fonoaudiología")))

        assertThat(updated.specialties).containsExactly(fono)
        assertThat(updated.content).isEqualTo("c2")
    }

    @Test
    fun `updateAnnouncement ignora especialidades si ninguna existe`() {
        val existing = Fixtures.announcement(specialties = mutableSetOf(kine))
        `when`(repo.findById(5L)).thenReturn(Optional.of(existing))

        val updated = service.updateAnnouncement(5L, EditAnnouncementRequest(null, null, listOf("Nada")))

        assertThat(updated.specialties).containsExactly(kine)
    }

    @Test
    fun `updateAnnouncement lanza si no existe`() {
        `when`(repo.findById(5L)).thenReturn(Optional.empty())

        assertThatThrownBy { service.updateAnnouncement(5L, EditAnnouncementRequest("t", null)) }
            .isInstanceOf(RuntimeException::class.java)
            .hasMessageContaining("id 5")
    }

    // ───────────── delete ─────────────

    @Test
    fun `deleteAnnouncement devuelve false si no existe y no borra nada`() {
        `when`(repo.findById(5L)).thenReturn(Optional.empty())

        assertThat(service.deleteAnnouncement(5L)).isFalse
        verify(repo, never()).deleteById(5L)
    }

    @Test
    fun `deleteAnnouncement borra imagenes y archivos de Cloudinary y luego el anuncio`() {
        val a = Fixtures.announcement(images = mutableListOf("img1", "img2"), files = mutableListOf("doc1"))
        `when`(repo.findById(5L)).thenReturn(Optional.of(a))
        `when`(cloudinaryService.deleteFileEnhanced("img1", "image")).thenReturn(true)
        `when`(cloudinaryService.deleteFileEnhanced("img2", "image")).thenReturn(false)
        `when`(cloudinaryService.deleteFileEnhanced("doc1", "raw")).thenReturn(true)

        assertThat(service.deleteAnnouncement(5L)).isTrue

        verify(cloudinaryService).deleteFileEnhanced("img1", "image")
        verify(cloudinaryService).deleteFileEnhanced("img2", "image")
        verify(cloudinaryService).deleteFileEnhanced("doc1", "raw")
        verify(repo).deleteById(5L)
    }

    @Test
    fun `deleteAnnouncement sigue aunque Cloudinary falle`() {
        val a = Fixtures.announcement(images = mutableListOf("img"), files = mutableListOf("doc"))
        `when`(repo.findById(5L)).thenReturn(Optional.of(a))
        `when`(cloudinaryService.deleteFileEnhanced("img", "image")).thenThrow(RuntimeException("cloudinary down"))
        `when`(cloudinaryService.deleteFileEnhanced("doc", "raw")).thenThrow(RuntimeException("cloudinary down"))

        assertThat(service.deleteAnnouncement(5L)).isTrue
        verify(repo).deleteById(5L)
    }

    @Test
    fun `deleteAnnouncement devuelve false si falla la base`() {
        `when`(repo.findById(5L)).thenReturn(Optional.of(Fixtures.announcement()))
        doThrow(RuntimeException("db")).`when`(repo).deleteById(5L)

        assertThat(service.deleteAnnouncement(5L)).isFalse
    }

    @Test
    fun `updateAnnouncementFiles persiste el anuncio`() {
        val a = Fixtures.announcement(images = mutableListOf("x"))
        assertThat(service.updateAnnouncementFiles(a)).isSameAs(a)
        verify(repo).save(a)
    }
}
