package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateReportRequest
import ar.edu.itba.harmos.dtos.requests.EditReportRequest
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.AppUserRole
import ar.edu.itba.harmos.models.Notification
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.Report
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.persistence.containsText
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ReportService(
    private val reportRepository: ReportRepository,
    private val patientService: PatientService,
    private val specialtyService: SpecialtyService,
    private val cloudinaryService: CloudinaryService,
    private val notificationService: NotificationService,
    private val asyncNotificationService: AsyncNotificationService
) {

    private val logger = LoggerFactory.getLogger(ReportService::class.java)

    fun isAdmin(user: AppUser): Boolean {
        return user.roles.any { it.role == AppUserRole.ADMINISTRATOR.roleName }
    }

    /** True when the doctor is assigned to the patient; false when they aren't or the patient doesn't exist. */
    @Transactional(readOnly = true)
    fun isDoctorAssignedToPatient(doctor: AppUser, patientId: Long): Boolean {
        val patient = patientService.getPatientById(patientId) ?: return false
        return patient.doctors.any { it.id == doctor.id }
    }

    private val allowedSortFields = setOf("id", "title", "date")
    private val allowedSortDirections = setOf("asc", "desc")

    private fun byTitle(title: String?) = Specification<Report> { root, _, cb ->
        if (title != null) cb.containsText(root.get("title"), title) else null
    }

    private fun byPatientId(patientId: Long?) = Specification<Report> { root, _, cb ->
        if (patientId != null) cb.equal(root.get<Any>("patient").get<Long>("id"), patientId) else null
    }

    private fun bySpecialtyId(specialtyId: Long?) = Specification<Report> { root, _, cb ->
        if (specialtyId != null) cb.equal(root.get<Any>("specialty").get<Long>("id"), specialtyId) else null
    }

    private fun byDoctorId(doctorId: Long?) = Specification<Report> { root, _, cb ->
        if (doctorId != null) cb.equal(root.get<Any>("doctor").get<Long>("id"), doctorId) else null
    }

    // Returns reports whose patient is assigned to the given doctor (via patient_doctor join table).
    private fun byPatientOfDoctor(doctorId: Long?) = Specification<Report> { root, query, cb ->
        if (doctorId != null) {
            val subquery = query!!.subquery(Long::class.java)
            val patientRoot = subquery.from(Patient::class.java)
            val doctorJoin = patientRoot.join<Patient, AppUser>("doctors")
            subquery.select(patientRoot.get("id"))
                .where(cb.equal(doctorJoin.get<Long>("id"), doctorId))
            root.get<Patient>("patient").get<Long>("id").`in`(subquery)
        } else null
    }

    private fun buildSpec(
        title: String?,
        patientId: Long?,
        specialtyId: Long?,
        doctorId: Long?
    ): Specification<Report> =
        Specification.where(byTitle(title))
            .and(byPatientId(patientId))
            .and(bySpecialtyId(specialtyId))
            .and(byDoctorId(doctorId))

    private fun buildPageable(page: Int, size: Int, sortBy: String?, sortDirection: String?): Pageable {
        // Whitelist sortBy: only id/title/date are accepted; otherwise fall back to date.
        val field = if (sortBy != null && allowedSortFields.contains(sortBy)) sortBy else "date"

        // Whitelist sortDirection: only asc/desc; otherwise fall back to desc.
        val normalizedDir = sortDirection?.lowercase()
        val direction = if (normalizedDir != null && allowedSortDirections.contains(normalizedDir)) {
            Sort.Direction.fromString(normalizedDir)
        } else {
            if (sortDirection != null) {
                logger.warn("Invalid sortDirection '{}', defaulting to DESC", sortDirection)
            }
            Sort.Direction.DESC
        }

        // Case-insensitive ordering for title (locale-aware via DB collation when LOWER is applied).
        val order = if (field == "title") {
            Sort.Order(direction, field).ignoreCase()
        } else {
            Sort.Order(direction, field)
        }
        return PageRequest.of(page, size, Sort.by(order))
    }

    fun createReportWithFile(createReportRequest: CreateReportRequest, doctor: AppUser, fileUrl: String): Report? {
        val patient = patientService.getPatientById(createReportRequest.patientId)
            ?: return null

        val specialty = specialtyService.getSpecialtyById(createReportRequest.specialtyId)
            ?: return null

        if (!isAdmin(doctor)) {
            if (!patient.doctors.contains(doctor)) {
                throw IllegalAccessException("El doctor no tiene acceso a este paciente")
            }

            if (doctor.specialty != specialty) {
                throw IllegalAccessException("El doctor no tiene esta especialidad")
            }
        }

        val report = Report(
            title = createReportRequest.title,
            patient = patient,
            doctor = doctor,
            specialty = specialty,
            fileUrl = fileUrl
        )

        val savedReport = reportRepository.save(report)

        // Notify every doctor of the patient except the report's author.
        val recipients = patient.doctors.filter { it.id != doctor.id }
        if (recipients.isNotEmpty()) {
            try {
                val creatorName = "${doctor.firstName} ${doctor.lastName}"
                val notifications = recipients.map { recipient ->
                    Notification(
                        message = "Se ha creado un nuevo informe por $creatorName para tu paciente ${savedReport.patient.firstName} ${savedReport.patient.lastName}: ${savedReport.title}",
                        user = recipient,
                        reportId = savedReport.id
                    )
                }
                notificationService.createBatch(notifications)
                asyncNotificationService.sendReportCreatedEmailAsync(savedReport, recipients, doctor)
            } catch (e: Exception) {
                logger.error("Error creating notifications for report ${savedReport.id}", e)
            }
        }

        return savedReport
    }

    fun updateReport(id: Long, editReportRequest: EditReportRequest, doctor: AppUser, newFile: org.springframework.web.multipart.MultipartFile? = null): Report? {
        val report = getReportById(id) ?: return null

        val patient = if (editReportRequest.patientId != null) {
            val newPatient = patientService.getPatientById(editReportRequest.patientId)
                ?: throw IllegalArgumentException("Paciente no encontrado")

            if (!isAdmin(doctor) && !newPatient.doctors.contains(doctor)) {
                throw IllegalAccessException("El doctor no tiene acceso a este paciente")
            }
            newPatient
        } else {
            report.patient
        }

        val specialty = if (editReportRequest.specialtyId != null) {
            val newSpecialty = specialtyService.getSpecialtyById(editReportRequest.specialtyId)
                ?: throw IllegalArgumentException("Especialidad no encontrada")

            if (!isAdmin(doctor) && doctor.specialty != newSpecialty) {
                throw IllegalAccessException("El doctor no tiene esta especialidad")
            }
            newSpecialty
        } else {
            report.specialty
        }

        var newFileUrl = report.fileUrl
        if (newFile != null && !newFile.isEmpty) {
            try {
                // Images (jpg/jpeg/png by MIME) go through uploadImage, documents through
                // uploadDocument. The controller has already validated extension and MIME.
                val mime = newFile.contentType
                val isImage = mime == "image/jpeg" || mime == "image/jpg" || mime == "image/png"
                val uploadedFileUrl = if (isImage) {
                    cloudinaryService.uploadImage(newFile, "reports")
                } else {
                    cloudinaryService.uploadDocument(newFile, "reports")
                }
                if (uploadedFileUrl.isBlank()) {
                    throw RuntimeException("Error al subir el nuevo archivo")
                }

                if (report.fileUrl.isNotBlank()) {
                    try {
                        logger.info("Attempting to delete old report file: {}", report.fileUrl)
                        val deleted = cloudinaryService.deleteByUrl(report.fileUrl)
                        if (!deleted) {
                            logger.warn("Failed to delete old report file from Cloudinary: {}", report.fileUrl)
                        } else {
                            logger.info("Successfully deleted old report file from Cloudinary")
                        }
                    } catch (e: Exception) {
                        logger.error("Error eliminando archivo anterior {}", report.fileUrl, e)
                    }
                }

                newFileUrl = uploadedFileUrl
            } catch (e: Exception) {
                logger.error("Error actualizando archivo del informe", e)
                throw RuntimeException("Error al actualizar el archivo del informe: ${e.message}")
            }
        }

        val updatedReport = Report(
            title = editReportRequest.title ?: report.title,
            patient = patient,
            doctor = report.doctor,
            specialty = specialty,
            fileUrl = newFileUrl,
            date = report.date,
            id = report.id
        )

        val savedReport = reportRepository.save(updatedReport)

        // Notify the original author, unless they made the edit.
        if (savedReport.doctor.id != doctor.id) {
            try {
                val editorName = "${doctor.firstName} ${doctor.lastName}"
                val notification = Notification(
                    message = "Se ha modificado por $editorName tu informe del paciente ${savedReport.patient.firstName} ${savedReport.patient.lastName}: ${savedReport.title}",
                    user = savedReport.doctor,
                    reportId = savedReport.id
                )
                notificationService.create(notification)
                asyncNotificationService.sendReportModifiedEmailAsync(savedReport, doctor)
            } catch (e: Exception) {
                logger.error("Error creating notification for report update ${savedReport.id}", e)
            }
        }

        return savedReport
    }

    fun deleteReport(id: Long, doctor: AppUser): Boolean {
        val report = getReportById(id) ?: return false

        return try {
            try {
                logger.info("Attempting to delete report file: {}", report.fileUrl)
                val deleted = cloudinaryService.deleteByUrl(report.fileUrl)
                if (!deleted) {
                    logger.warn("Failed to delete report file from Cloudinary: {}", report.fileUrl)
                } else {
                    logger.info("Successfully deleted report file from Cloudinary")
                }
            } catch (e: Exception) {
                logger.error("Error eliminando archivo {}", report.fileUrl, e)
            }

            reportRepository.deleteById(id)
            true
        } catch (e: Exception) {
            logger.error("Error eliminando informe {}", id, e)
            false
        }
    }

    fun getReportById(id: Long): Report? {
        val opt = reportRepository.findById(id)
        return if (opt.isPresent) {
            opt.get()
        } else {
            null
        }
    }

    fun getReportsByDoctorId(doctorId: Long): List<Report> {
        return reportRepository.findByDoctorIdOrderByDateDesc(doctorId)
    }

    fun getReportsForDoctor(doctor: AppUser, patientId: Long? = null, specialtyId: Long? = null): List<Report> {
        return when {
            patientId != null && specialtyId != null -> {
                val reports = reportRepository.findByPatientIdAndSpecialtyIdOrderByDateDesc(patientId, specialtyId)
                reports.filter { canDoctorAccessReport(doctor, it) }
            }
            patientId != null -> {
                val reports = reportRepository.findByPatientIdOrderByDateDesc(patientId)
                reports.filter { canDoctorAccessReport(doctor, it) }
            }
            specialtyId != null -> {
                val reports = reportRepository.findBySpecialtyId(specialtyId)
                reports.filter { canDoctorAccessReport(doctor, it) }
            }
            else -> getReportsByDoctorId(doctor.id)
        }
    }

    private fun canDoctorAccessReport(doctor: AppUser, report: Report): Boolean {
        return report.doctor.id == doctor.id || report.patient.doctors.contains(doctor)
    }

    /**
     * Get all reports with pagination, optional filters, and sorting (for admins).
     */
    fun getAllReportsPaginated(
        patientId: Long? = null,
        specialtyId: Long? = null,
        doctorId: Long? = null,
        title: String? = null,
        page: Int = 0,
        size: Int = 10,
        sortBy: String? = null,
        sortDirection: String? = null
    ): Page<Report> {
        val titleFilter = if (title.isNullOrBlank()) null else title.trim()
        val spec = buildSpec(titleFilter, patientId, specialtyId, doctorId)
        val pageable = buildPageable(page, size, sortBy, sortDirection)
        return reportRepository.findAll(spec, pageable)
    }

    fun getAllReportsPaginated(
        patientId: Long? = null,
        specialtyId: Long? = null,
        doctorId: Long? = null,
        title: String? = null,
        pageable: Pageable
    ): Page<Report> {
        val titleFilter = if (title.isNullOrBlank()) null else title.trim()
        val spec = buildSpec(titleFilter, patientId, specialtyId, doctorId)
        return reportRepository.findAll(spec, pageable)
    }

    /**
     * Get reports for a doctor with pagination, optional filters, and sorting.
     */
    fun getReportsForDoctorPaginated(
        doctor: AppUser,
        patientId: Long? = null,
        specialtyId: Long? = null,
        doctorId: Long? = null,
        title: String? = null,
        page: Int = 0,
        size: Int = 10,
        sortBy: String? = null,
        sortDirection: String? = null
    ): Page<Report> {
        val titleFilter = if (title.isNullOrBlank()) null else title.trim()
        val spec = Specification.where(byPatientOfDoctor(doctor.id))
            .and(byTitle(titleFilter))
            .and(byPatientId(patientId))
            .and(bySpecialtyId(specialtyId))
            .and(byDoctorId(doctorId))
        val pageable = buildPageable(page, size, sortBy, sortDirection)
        return reportRepository.findAll(spec, pageable)
    }

    fun getReportsForDoctorPaginated(
        doctor: AppUser,
        patientId: Long? = null,
        specialtyId: Long? = null,
        doctorId: Long? = null,
        title: String? = null,
        pageable: Pageable
    ): Page<Report> {
        val titleFilter = if (title.isNullOrBlank()) null else title.trim()
        val spec = Specification.where(byPatientOfDoctor(doctor.id))
            .and(byTitle(titleFilter))
            .and(byPatientId(patientId))
            .and(bySpecialtyId(specialtyId))
            .and(byDoctorId(doctorId))
        return reportRepository.findAll(spec, pageable)
    }
}
