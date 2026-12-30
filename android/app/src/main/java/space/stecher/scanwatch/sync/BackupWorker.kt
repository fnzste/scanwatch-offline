package space.stecher.scanwatch.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import space.stecher.scanwatch.data.WatchManager
import java.util.concurrent.TimeUnit

/** Periodic backup into the user's folder. Rescheduled whenever the interval changes. */
class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        private const val NAME = "scanwatch-backup"

        fun schedule(ctx: Context, intervalDays: Int) {
            val wm = WorkManager.getInstance(ctx)
            if (intervalDays <= 0) { wm.cancelUniqueWork(NAME); return }
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<BackupWorker>(intervalDays.toLong(), TimeUnit.DAYS).build())
        }
    }

    override suspend fun doWork(): Result {
        val wm = WatchManager.get(applicationContext)
        if (wm.backups.folder() == null) return Result.failure()
        return try { wm.backup(); Result.success() }
        catch (e: Exception) { if (runAttemptCount < 3) Result.retry() else Result.failure() }
    }
}
