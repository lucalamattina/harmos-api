package ar.edu.itba.harmos.persistence

import ar.edu.itba.harmos.models.Report
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.repository.PagingAndSortingRepository
import org.springframework.stereotype.Repository

@Repository
interface ReportRepository : PagingAndSortingRepository<Report, Long>, JpaSpecificationExecutor<Report> {
    fun findByPatientId(patientId: Long): List<Report>
    fun findByDoctorId(doctorId: Long): List<Report>
    fun findBySpecialtyId(specialtyId: Long): List<Report>
    fun findByPatientIdAndSpecialtyId(patientId: Long, specialtyId: Long): List<Report>
    fun findByPatientIdOrderByDateDesc(patientId: Long): List<Report>
    fun findByPatientIdAndSpecialtyIdOrderByDateDesc(patientId: Long, specialtyId: Long): List<Report>
    fun findByDoctorIdOrderByDateDesc(doctorId: Long): List<Report>
    fun existsByDoctorId(doctorId: Long): Boolean
    fun existsBySpecialtyId(specialtyId: Long): Boolean
}