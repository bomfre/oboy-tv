package tv.oboy.app.features.sports

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import tv.oboy.app.core.platform.OboyFiles
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal actual object SportsNotifier {
    private const val CHANNEL = "sports_alerts"
    private const val TAG = "sports_alert"
    private var lastScheduled: Set<String> = emptySet()

    private fun context(): Context? = runCatching { OboyFiles.requireContext() }.getOrNull()

    actual fun schedule(list: List<SportsNotification>) {
        val ctx = context() ?: return
        val ids = list.map { "${it.id}@${it.atEpochMs}" }.toSet()
        if (ids == lastScheduled) return
        lastScheduled = ids
        ensureChannel(ctx)
        val wm = WorkManager.getInstance(ctx)
        wm.cancelAllWorkByTag(TAG)
        val now = System.currentTimeMillis()
        for (n in list) {
            val delay = n.atEpochMs - now
            if (delay <= 0) continue
            val req = OneTimeWorkRequestBuilder<SportsAlertWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(Data.Builder().putString("id", n.id).putString("title", n.title).putString("text", n.text).build())
                .addTag(TAG)
                .build()
            wm.enqueueUniqueWork("$TAG:${n.id}", ExistingWorkPolicy.REPLACE, req)
        }
    }

    actual fun showNow(id: String, title: String, text: String) {
        val ctx = context() ?: return
        post(ctx, id, title, text)
    }

    internal fun post(ctx: Context, id: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        val pending = launch?.let {
            PendingIntent.getActivity(ctx, abs(id.hashCode()), it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(tv.oboy.app.R.drawable.ic_notification_small)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply { if (pending != null) setContentIntent(pending) }
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(abs(id.hashCode()), n) }
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Sports alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Kick-off reminders and goals for the teams you follow"
            },
        )
    }
}

class SportsAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.success()
        SportsNotifier.post(
            applicationContext,
            id,
            inputData.getString("title") ?: "Game starting soon",
            inputData.getString("text") ?: "",
        )
        return Result.success()
    }
}
