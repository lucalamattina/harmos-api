package ar.edu.itba.harmos.services

import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

data class StoredFilesOrphaned(val urls: List<String>)

@Component
class StoredFileCleaner(private val cloudinaryService: CloudinaryService) {

    @Async("taskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun deleteFiles(event: StoredFilesOrphaned) {
        event.urls.forEach { cloudinaryService.deleteByUrl(it) }
    }
}
