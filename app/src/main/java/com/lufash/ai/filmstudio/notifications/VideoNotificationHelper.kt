package com.lufash.ai.filmstudio.notifications

import android.Manifest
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
import com.lufash.ai.MainActivity
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.LiveProcessingJob

/**
 * Reliable Android notification helper for Lufash AI video generation lifecycle.
 * Strict guard: never sends a "video is ready" notification unless the provider confirmed
 * completion AND VideoRetrievalManager verified the video URL is accessible and non-expired.
 */
object VideoNotificationHelper {

    const val CHANNEL_ID = "lufash_video_generation_channel"
    const val CHANNEL_NAME = "Video Generation Updates"
    const val EXTRA_OPEN_FILM_RESULT_LOCAL_ID = "extra_open_film_result_local_id"
    const val EXTRA_OPEN_FILM_WORKSPACE = "extra_open_film_workspace"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts when video generation finishes, fails, or requires action."
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Posts "LUFASH AI — Your video is ready!" with Preview & Open Lufash AI actions.
     * Refuses to notify unless [job.isVideoReadyForDownload] is strictly true.
     */
    fun notifyVideoReady(context: Context, job: LiveProcessingJob): Boolean {
        if (!job.isVideoReadyForDownload) return false
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FILM_RESULT_LOCAL_ID, job.localId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            job.localId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val modelLabel = buildString {
            append(job.modelName)
            if (job.modelVersion.isNotBlank()) {
                append(" ")
                append(job.modelVersion)
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("LUFASH AI — Your video is ready!")
            .setContentText("$modelLabel completed and verified. Tap to preview.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$modelLabel on ${job.providerName} is complete and verified for playback & download."),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Preview", contentPendingIntent)
            .addAction(0, "Open Lufash AI", contentPendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(job.localId.hashCode(), notification)
            true
        }.getOrDefault(false)
    }

    fun notifyJobFailed(context: Context, job: LiveProcessingJob, reason: String): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FILM_WORKSPACE, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            (job.localId + "_err").hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val detail = reason.ifBlank { job.errorMessage.ifBlank { "Generation failed — open Lufash AI for details." } }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("LUFASH AI — Action required")
            .setContentText("${job.modelName}: $detail")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${job.modelName} (${job.providerName}): $detail"))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Open Lufash AI", contentPendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(job.localId.hashCode(), notification)
            true
        }.getOrDefault(false)
    }
}
