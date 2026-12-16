package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateScheduleRequest
import ar.edu.itba.harmos.exceptions.InvalidScheduleException
import ar.edu.itba.harmos.models.AppUser
import ar.edu.itba.harmos.models.Patient
import ar.edu.itba.harmos.models.Schedule
import ar.edu.itba.harmos.persistence.ScheduleRepository
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import javax.persistence.criteria.Predicate

@Service
class ScheduleService(private val scheduleRepository: ScheduleRepository) {
    // Same range as the calendar in harmos-web (scheduleHours.js).
    companion object {
        const val OPENING_HOUR = 8
        const val CLOSING_HOUR = 20
    }

    fun createSchedule(
            createScheduleRequest: CreateScheduleRequest,
            doctor: AppUser,
            patient: Patient
    ): Schedule {
        val totalMinutesTo: Int = if (createScheduleRequest.durationMinutes != null) {
            createScheduleRequest.hourFrom * 60 + createScheduleRequest.minuteFrom + createScheduleRequest.durationMinutes
        } else {
            val hourTo = createScheduleRequest.hourTo
                    ?: throw InvalidScheduleException("La hora de fin es obligatoria.")
            val minuteTo = createScheduleRequest.minuteTo
                    ?: throw InvalidScheduleException("La hora de fin es obligatoria.")
            hourTo * 60 + minuteTo
        }
        validateTimes(createScheduleRequest.hourFrom * 60 + createScheduleRequest.minuteFrom, totalMinutesTo)
        val schedule =
                Schedule(
                        createScheduleRequest.dayOfWeek,
                        createScheduleRequest.hourFrom,
                        createScheduleRequest.minuteFrom,
                        totalMinutesTo / 60,
                        totalMinutesTo % 60,
                        doctor,
                        patient
                )
        val isDuplicate = scheduleRepository.existsByDoctorAndPatientAndDayOfWeekAndHourFromAndMinuteFromAndHourToAndMinuteTo(
            doctor, patient, schedule.dayOfWeek, schedule.hourFrom, schedule.minuteFrom, schedule.hourTo, schedule.minuteTo
        )
        if (isDuplicate) {
            throw InvalidScheduleException("Ya existe un horario igual: mismo terapeuta, paciente, día y hora.")
        }
        return scheduleRepository.save(schedule)
    }

    private fun validateTimes(from: Int, to: Int) {
        if (to <= from) {
            throw InvalidScheduleException("La hora de fin tiene que ser posterior a la de inicio.")
        }
        if (from < OPENING_HOUR * 60 || to > CLOSING_HOUR * 60) {
            throw InvalidScheduleException("El horario tiene que estar entre las %02d:00 y las %02d:00.".format(OPENING_HOUR, CLOSING_HOUR))
        }
    }

    fun findAll(): Set<Schedule> {
        return scheduleRepository.findAll().toSet()
    }

    fun findAllByDoctor(doctor: AppUser): Set<Schedule> {
        return scheduleRepository.findByDoctor(doctor)
    }

    fun findFilteredSchedules(
        doctorId: Long?,
        patientId: Long?
    ): Set<Schedule> {
        val spec = Specification<Schedule> { root, query, criteriaBuilder ->
            val predicates = mutableListOf<Predicate>()

            doctorId?.let {
                predicates.add(criteriaBuilder.equal(root.get<AppUser>("doctor").get<Long>("id"), it))
            }

            patientId?.let {
                predicates.add(criteriaBuilder.equal(root.get<Patient>("patient").get<Long>("id"), it))
            }

            criteriaBuilder.and(*predicates.toTypedArray())
        }
        return scheduleRepository.findAll(spec).toSet()
    }

    fun deleteScheduleById(id: Long): Boolean {
        val schedule = scheduleRepository.findById(id)
        return if (schedule.isPresent) {
            scheduleRepository.delete(schedule.get())
            true
        } else {
            false
        }
    }
}
