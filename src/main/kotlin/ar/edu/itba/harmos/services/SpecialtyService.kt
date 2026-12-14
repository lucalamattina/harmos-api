package ar.edu.itba.harmos.services

import ar.edu.itba.harmos.dtos.requests.CreateSpecialtyRequest
import ar.edu.itba.harmos.dtos.requests.EditSpecialtyRequest
import ar.edu.itba.harmos.models.Specialty
import ar.edu.itba.harmos.persistence.SpecialtyRepository
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.AnnouncementRepository
import org.springframework.stereotype.Service

@Service
class SpecialtyService(
    private val specialtyRepository: SpecialtyRepository,
    private val appUserRepository: AppUserRepository,
    private val announcementRepository: AnnouncementRepository
) {

    fun createSpecialty(createSpecialtyRequest: CreateSpecialtyRequest): Specialty? {
        if (specialtyRepository.findByName(createSpecialtyRequest.name) != null) {
            return null
        }
        val applicationSpecialty = Specialty(createSpecialtyRequest.name)
        return specialtyRepository.save(applicationSpecialty)
    }

    fun getSpecialtyByName(name: String): Specialty? {
        return specialtyRepository.findByName(name)
    }

    fun getSpecialtyById(id: Long): Specialty? {
        val opt = specialtyRepository.findById(id)
        if (opt.isPresent) {
            return opt.get()
        }
        return null
    }

    fun getAllSpecialties(): List<Specialty> {
        return specialtyRepository.findAll()
    }

    fun deletePatientById(id: Long): Boolean {
        val specialtyOpt = specialtyRepository.findById(id)
        if (!specialtyOpt.isPresent) {
            return false
        }                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   
        val specialty = specialtyOpt.get()
        appUserRepository.findAll().forEach { user ->
            if (user.specialty == specialty) {
                user.specialty = null
                appUserRepository.save(user)
            }
        }
        announcementRepository.findAll().forEach { announcement ->
            if (announcement.specialties.remove(specialty)) {
                announcementRepository.save(announcement)
            }
        }
        specialtyRepository.delete(specialty)
        return true
    }

    fun updateSpecialty(id: Long, editSpecialtyRequest: EditSpecialtyRequest): Specialty? {
        val specialtyOpt = specialtyRepository.findById(id)
        if (!specialtyOpt.isPresent) {
            return null
        }
        
        val currentSpecialty = specialtyOpt.get()
        
        val newName = editSpecialtyRequest.name ?: currentSpecialty.name
        
        if (newName != currentSpecialty.name) {
            val existingSpecialty = specialtyRepository.findByName(newName)
            if (existingSpecialty != null) {
                throw IllegalArgumentException("Specialty with name '$newName' already exists")
            }
        }
        
        val updatedSpecialty = Specialty(newName, id = currentSpecialty.id)
        return specialtyRepository.save(updatedSpecialty)
    }
    
}