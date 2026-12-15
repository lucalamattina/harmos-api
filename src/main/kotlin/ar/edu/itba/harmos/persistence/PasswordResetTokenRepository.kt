package ar.edu.itba.harmos.persistence

import ar.edu.itba.harmos.models.PasswordResetToken
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface PasswordResetTokenRepository : JpaRepository<PasswordResetToken, Long> {
    fun findByToken(token: String): PasswordResetToken?
    fun findByUserEmail(email: String): PasswordResetToken?
    fun deleteByUserEmail(email: String)

    @Modifying
    @Query("DELETE FROM PasswordResetToken t WHERE t.user.id = :userId")
    fun deleteByUserId(@Param("userId") userId: Long)
} 