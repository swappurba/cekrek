package com.photobooth.photobooth.domain.usecase

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.photobooth.photobooth.data.drive.DriveUploadWorker
import java.util.concurrent.TimeUnit

class EnqueueDriveUploadUseCase(private val context: Context) {

    operator fun invoke(forceManualRetry: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DriveUploadWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(DriveUploadWorker.KEY_FORCE_MANUAL to forceManualRetry))
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            DriveUploadWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
