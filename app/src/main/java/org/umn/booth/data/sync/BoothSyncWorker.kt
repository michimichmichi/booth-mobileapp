package org.umn.booth.data.sync

import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.data.repository.BoothRepository

/**
 * Pushes queued SQLite operations when Android reports a usable network.
 * The worker is idempotent because the repository keeps stable operation keys
 * and the remote writes use upsert/duplicate-safe operations.
 */
class BoothSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        SupabaseClient.initialize(applicationContext)
        val repository = BoothRepository(applicationContext)
        return try {
            val pendingBefore = repository.pendingSyncCount()
            repository.syncPendingChanges()
            val pendingAfter = repository.pendingSyncCount()
            if (pendingBefore > 0 && pendingAfter == 0) notifySyncComplete()
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private fun notifySyncComplete() {
        val channelId = "booth_sync"
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "BOOTH sync", NotificationManager.IMPORTANCE_LOW))
        }
        try {
            NotificationManagerCompat.from(applicationContext).notify(
                4101,
                NotificationCompat.Builder(applicationContext, channelId)
                    .setSmallIcon(org.umn.booth.R.drawable.ic_launcher_foreground)
                    .setContentTitle("BOOTH data synced")
                    .setContentText("Your offline changes are now saved online.")
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .build()
            )
        } catch (_: SecurityException) {
            // Notifications are optional if the user denied the runtime permission.
        }
    }
}
