package pl.prawko.prestige.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sync: SyncRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (sync.sync()) {
        SyncResult.Offline -> Result.retry()
        else -> Result.success() // błąd danych poprawi kolejna dobowa synchronizacja
    }

    companion object {
        /** Synchronizacja przy starcie aplikacji i raz na dobę, tylko z siecią. */
        fun schedule(context: Context) {
            val network = Constraints(requiredNetworkType = NetworkType.CONNECTED)
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                "sync-daily",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS).setConstraints(network).build(),
            )
            wm.enqueueUniqueWork(
                "sync-start",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(network).build(),
            )
        }
    }
}
