package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreatePatientRequest
import ar.edu.itba.harmos.dtos.requests.EditPatientRequest
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.PatientStatus
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.PatientRepository
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.persistence.ScheduleRepository
import ar.edu.itba.harmos.persistence.matchesFullName
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import javax.persistence.criteria.Join
import javax.persistence.criteria.Predicate

@Service
class PatientService(
    private val patientRepository: PatientRepository,
    private val appUserRepository: AppUserRepository,
    private val scheduleRepository: ScheduleRepository,
    private val reportRepository: ReportRepository,
    private val eventPublisher: ApplicationEventPublisher
) {

    @Transactional
    fun createPatient(createPatientRequest: CreatePatientRequest): Patient {
        val doctors = createPatientRequest.doctorIds?.let {
            appUserRepository.findAllById(it)
        } ?: mutableListOf()

        val patient = Patient(
            firstName = createPatientRequest.firstName,
            lastName = createPatientRequest.lastName,
            phone = createPatientRequest.phone,
            status = createPatientRequest.status,
            doctors = doctors.toMutableList(),
            reports = emptyList()
        )
        return patientRepository.save(patient)
    }

    @Transactional(readOnly = true)
    fun getPatients(
        name: String?,
        doctor: String?,
        specialty: String?,
        status: PatientStatus?,
        doctorId: Long?,
        pageable: Pageable
    ): Page<Patient> {
        val spec = Specification<Patient> { root, criteriaQuery, criteriaBuilder ->
            val predicates = mutableListOf<Predicate>()
            // Use distinct to avoid duplicates when joining with doctors
            criteriaQuery.distinct(true)

            name?.let { predicates.add(criteriaBuilder.matchesFullName(root, it)) }

            if (doctor != null || specialty != null || doctorId != null) {
                val doctorsJoin: Join<Patient, AppUser> = root.join("doctors")

                doctor?.let { predicates.add(criteriaBuilder.matchesFullName(doctorsJoin, it)) }

                specialty?.let {
                    val specialtyJoin: Join<AppUser, Specialty> = doctorsJoin.join("specialty")
                    predicates.add(criteriaBuilder.equal(specialtyJoin.get<String>("name"), it))
                }

                doctorId?.let {
                    predicates.add(criteriaBuilder.equal(doctorsJoin.get<Long>("id"), it))
                }
            }

            status?.let {
                predicates.add(criteriaBuilder.equal(root.get<PatientStatus>("status"), it))
            }

            criteriaBuilder.and(*predicates.toTypedArray())
        }
        return patientRepository.findAll(spec, pageable)
    }

    @Transactional(readOnly = true)
    fun getPatientById(id: Long): Patient? {
        return patientRepository.findById(id).orElse(null)
    }

    @Transactional
    fun deletePatientById(id: Long): Boolean {
        val patient = patientRepository.findById(id).orElse(null) ?: return false
        val fileUrls = reportRepository.findByPatientId(id).map { it.fileUrl }
        scheduleRepository.deleteByPatientId(id)
        patientRepository.delete(patient)
        eventPublisher.publishEvent(StoredFilesOrphaned(fileUrls))
        return true
    }

    @Transactional
    fun addDoctorToPatient(patientId: Long, doctorId: Long): Boolean {
        if (!patientRepository.existsById(patientId)) return false
        if (!appUserRepository.existsById(doctorId)) return false
        patientRepository.addDoctorToPatient(patientId, doctorId)
        return true
    }

    @Transactional
    fun removeDoctorFromPatient(patientId: Long, doctorId: Long): Boolean {
        if (!patientRepository.existsById(patientId)) return false
        if (!appUserRepository.existsById(doctorId)) return false
        patientRepository.removeDoctorFromPatient(patientId, doctorId)
        return true
    }

    @Transactional
    fun updatePatient(id: Long, editRequest: EditPatientRequest): Patient {
        val patient = patientRepository.findById(id)
            .orElseThrow { RuntimeException("Patient not found with id $id") }

        editRequest.firstName?.let { patient.firstName = it }
        editRequest.lastName?.let { patient.lastName = it }
        editRequest.phone?.let { patient.phone = it }
        editRequest.status?.let { patient.status = it }

        if (editRequest.doctorIds != null) {
            val newDoctors = appUserRepository.findAllById(editRequest.doctorIds)
            patient.doctors.clear()
            patient.doctors.addAll(newDoctors)
        }

        return patientRepository.save(patient)
    }
}