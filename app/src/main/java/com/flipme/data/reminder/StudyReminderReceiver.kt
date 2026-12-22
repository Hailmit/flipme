package com.flipme.data.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.flipme.MainActivity
import com.flipme.R
import com.flipme.data.local.FlipMeDatabase
import com.flipme.data.preferences.ThemePreferences
import com.flipme.domain.model.CardQueue
import com.flipme.domain.model.CardState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StudyReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = ThemePreferences(context)
                val config = prefs.reminderConfig.first()
                if (!config.enabled) return@launch

                // Always re-schedule for the next day (and on device reboot)
                StudyReminderScheduler.scheduleDaily(context, config.hour, config.minute)
                if (intent?.action == Intent.ACTION_BOOT_COMPLETED) return@launch

                val db = FlipMeDatabase.create(context)
                val now = System.currentTimeMillis()
                val dueCount = try {
                    db.cardDao().getAll().count { card ->
                        card.queue == CardQueue.NORMAL.value && (
                            card.state == CardState.NEW.value ||
                                card.state == CardState.LEARNING.value ||
                                card.state == CardState.RELEARNING.value ||
                                (card.state == CardState.REVIEW.value && card.dueAt <= now)
                            )
                    }
                } finally {
                    db.close()
                }

                if (dueCount > 0) {
                    showNotification(context, dueCount)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotification(context: Context, dueCount: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Đến giờ ôn tập cùng FlipMe!")
            .setContentText("Bạn còn $dueCount thẻ đang chờ hôm nay. Học vài phút để giữ Streak nhé!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Nhắc nhở học tập",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Thông báo nhắc ôn tập flashcard hàng ngày khi còn thẻ đến hạn."
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "flipme_study_reminder"
        private const val NOTIFICATION_ID = 5001
    }
}
