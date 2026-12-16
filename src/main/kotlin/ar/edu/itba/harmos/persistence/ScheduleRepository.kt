package ar.edu.itba.harmos.persistence

import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.Schedule
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.data.repository.CrudRepository
import org.springframework.stereotype.Repository
import java.time.DayOfWeek

@Repository
interface ScheduleRepository : CrudRepository<Schedule, Long>, JpaSpecificationExecutor<Schedule> {
    fun findByDoctor(doctor: AppUser): Set<Schedule>

    fun existsByDoctorAndPatientAndDayOfWeekAndHourFromAndMinuteFromAndHourToAndMinuteTo(
        doctor: AppUser, patient: Patient, dayOfWeek: DayOfWeek, hourFrom: Int, minuteFrom: Int, hourTo: Int, minuteTo: Int
    ): Boolean

    @Modifying
    @Query("DELETE FROM Schedule s WHERE s.doctor.id = :doctorId")
    fun deleteByDoctorId(@Param("doctorId") doctorId: Long)

    @Modifying
    @Query("DELETE FROM Schedule s WHERE s.patient.id = :patientId")
    fun deleteByPatientId(@Param("patientId") patientId: Long)
}
