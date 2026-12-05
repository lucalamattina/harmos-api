package ar.edu.itba.harmos.app.config

import ar.edu.itba.harmos.app.config.demo.DemoAssetUploader
import ar.edu.itba.harmos.app.config.demo.DemoData
import ar.edu.itba.harmos.persistence.AppUserRepository
import ar.edu.itba.harmos.persistence.ReportRepository
import ar.edu.itba.harmos.services.CloudinaryService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.test.annotation.DirtiesContext
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * Boots the application with repopulate=true, the way production does with REPOPULATE=true:
 * the seed must run through the real run() path and inside a single transaction, so a restart
 * mid-seed cannot leave the database wiped or half-loaded.
 */
@SpringBootTest(properties = ["app.database.repopulate=true"])
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DataInitializerStartupTest {

    class RecordingUploader(cloudinaryService: CloudinaryService) : DemoAssetUploader(cloudinaryService) {
        val transactionActive = mutableListOf<Boolean>()

        override fun uploadImage(resourcePath: String, folder: String): String? {
            transactionActive += TransactionSynchronizationManager.isActualTransactionActive()
            return "https://res.test/img.png"
        }

        override fun uploadDocument(resourcePath: String, folder: String): String? {
            transactionActive += TransactionSynchronizationManager.isActualTransactionActive()
            return "https://res.test/doc.pdf"
        }
    }

    @TestConfiguration
    class Config {
        @Bean
        @Primary
        fun recordingUploader(cloudinaryService: CloudinaryService) = RecordingUploader(cloudinaryService)
    }

    @Autowired private lateinit var uploader: RecordingUploader
    @Autowired private lateinit var appUserRepository: AppUserRepository
    @Autowired private lateinit var reportRepository: ReportRepository

    @Test
    fun `startup seed runs inside a transaction and loads the catalog`() {
        assertThat(uploader.transactionActive).isNotEmpty()
        assertThat(uploader.transactionActive).allMatch { it }
        assertThat(appUserRepository.count()).isEqualTo(DemoData.users.size.toLong())
        assertThat(reportRepository.count()).isEqualTo(DemoData.reports.size.toLong())
    }
}
