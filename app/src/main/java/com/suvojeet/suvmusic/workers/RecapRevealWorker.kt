package com.suvojeet.suvmusic.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.suvojeet.suvmusic.MainActivity
import com.suvojeet.suvmusic.R
import com.suvojeet.suvmusic.recap.RecapGenerator
import com.suvojeet.suvmusic.recap.RecapSchedule
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Runs daily; on or after 3 December it posts one "your Recap is ready" notification per year. */
@HiltWorker
class RecapRevealWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val recapGenerator: RecapGenerator
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val now = System.currentTimeMillis()
            if (!RecapSchedule.isRevealSeason(now)) return Result.success()
            val year = RecapSchedule.availableYear(now)
            val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getInt(KEY_NOTIFIED_YEAR, 0) == year) return Result.success()
            if (!recapGenerator.hasListening(year)) return Result.success()

            if (notify(year)) prefs.edit().putInt(KEY_NOTIFIED_YEAR, year).apply()
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Recap reveal check failed", e)
            Result.retry()
        }
    }

    private fun notify(year: Int): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "SuvMusic Recap", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Your yearly listening Recap"
                }
            )
        }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("suvmusic://recap")).apply {
            setClass(applicationContext, MainActivity::class.java)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle("Your $year Recap is here 🎧")
            .setContentText("Your top songs, artists and genres of $year are ready.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Your top songs, artists, genres and listening personality of $year are ready. Tap to relive your year in music.")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val compat = NotificationManagerCompat.from(applicationContext)
        if (!compat.areNotificationsEnabled()) return false
        return try {
            compat.notify(NOTIFICATION_ID, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    companion object {
        const val WORK_NAME = "RecapRevealCheck"
        private const val TAG = "RecapRevealWorker"
        private const val CHANNEL_ID = "recap_channel"
        private const val NOTIFICATION_ID = 0x5EC4
        private const val PREFS = "recap_prefs"
        private const val KEY_NOTIFIED_YEAR = "notified_year"
    }
}
