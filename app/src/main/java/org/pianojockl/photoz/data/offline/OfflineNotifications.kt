package org.pianojockl.photoz.data.offline

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.pianojockl.photoz.MainActivity
import org.pianojockl.photoz.R
import java.security.MessageDigest

/** Progress notifications for offline folder downloads. */
object OfflineNotifications {

    private const val CHANNEL_ID = "offline_downloads"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.offline_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.offline_notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyProgress(context: Context, shareId: String, path: String, done: Int, total: Int) {
        ensureChannel(context)
        val label = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }
        val notification = builder(context, label)
            .setContentText(context.getString(R.string.offline_notification_downloading, done, total))
            .setProgress(total.coerceAtLeast(1), done.coerceIn(0, total.coerceAtLeast(1)), total <= 0)
            .setOngoing(true)
            .build()
        notify(context, shareId, path, notification)
    }

    fun notifyDone(context: Context, shareId: String, path: String, recursive: Boolean) {
        ensureChannel(context)
        val label = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }
        val text = context.getString(R.string.offline_notification_done)
        val notification = builder(context, label)
            .setContentText(text)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()
        notify(context, shareId, path, notification)
    }

    fun notifyFailed(context: Context, shareId: String, path: String) {
        ensureChannel(context)
        val label = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }
        val notification = builder(context, label)
            .setContentText(context.getString(R.string.offline_notification_failed))
            .setOngoing(false)
            .setAutoCancel(true)
            .build()
        notify(context, shareId, path, notification)
    }

    fun cancel(context: Context, shareId: String, path: String) {
        val manager = NotificationManagerCompat.from(context)
        runCatching { manager.cancel(notificationId(shareId, path)) }
    }

    private fun builder(context: Context, title: String): NotificationCompat.Builder {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sift)
            .setContentTitle(title)
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .setSilent(true)
    }

    private fun notify(context: Context, shareId: String, path: String, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId(shareId, path), notification)
        }
    }

    private fun notificationId(shareId: String, path: String): Int {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$shareId|$path".toByteArray(Charsets.UTF_8))
        return (digest[0].toInt() and 0xFF) * 256 + (digest[1].toInt() and 0xFF)
    }
}
