package com.pocketdost.kiki.notifications

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pocketdost.kiki.MainActivity
import com.pocketdost.kiki.R
import java.util.Calendar

class TimerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_TIMER
        val label = intent.getStringExtra(EXTRA_LABEL)?.ifBlank { "Timer" } ?: "Timer"

        val activeCharId = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("active_character_id", "kiki")
        val charName = com.pocketdost.kiki.model.CharacterRegistry.byId(activeCharId).displayName

        if (kind == KIND_CHECKIN) {
            postNotification(
                context = context,
                channelId = CHECKIN_CHANNEL_ID,
                channelName = "Pocket Dost Check-ins",
                notificationId = CHECKIN_NOTIFICATION_ID,
                title = intent.getStringExtra(EXTRA_TITLE) ?: "$charName is around",
                text = label,
            )
            // Schedule the next day's check-in automatically
            scheduleDailyCheckIn(context)
        } else {
            postNotification(
                context = context,
                channelId = TIMER_CHANNEL_ID,
                channelName = "Pocket Dost Timers",
                notificationId = TIMER_NOTIFICATION_ID,
                title = "Time's up — $label",
                text = "Your $charName timer just finished!",
            )
            // Clear persisted timer target so app doesn't restore an expired timer
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_TIMER_END_MS)
                .remove(KEY_TIMER_LABEL)
                .remove(KEY_TIMER_PAUSED_SEC)
                .apply()
        }
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        channelName: String,
        notificationId: Int,
        title: String,
        text: String,
    ) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                channelName,
                if (channelId == TIMER_CHANNEL_ID) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                enableVibration(channelId == TIMER_CHANNEL_ID)
            }
            mgr.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }

        val notification = builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .build()

        mgr.notify(notificationId, notification)
    }

    companion object {
        const val PREFS_NAME = "pocket_dost_prefs"
        const val KEY_TIMER_END_MS = "active_timer_end_ms"
        const val KEY_TIMER_LABEL = "active_timer_label"
        const val KEY_TIMER_PAUSED_SEC = "active_timer_paused_sec"

        private const val EXTRA_KIND = "kind"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_LABEL = "label"
        private const val KIND_TIMER = "timer"
        private const val KIND_CHECKIN = "checkin"

        private const val TIMER_REQUEST_CODE = 4201
        private const val CHECKIN_REQUEST_CODE = 4202
        private const val TIMER_CHANNEL_ID = "kiki_timer_channel"
        private const val CHECKIN_CHANNEL_ID = "kiki_checkin_channel"
        private const val TIMER_NOTIFICATION_ID = 7701
        private const val CHECKIN_NOTIFICATION_ID = 7702

        fun scheduleTimerAlarm(context: Context, triggerAtMillis: Long, label: String) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
                putExtra(EXTRA_KIND, KIND_TIMER)
                putExtra(EXTRA_LABEL, label)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                TIMER_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        }

        fun cancelTimerAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
                putExtra(EXTRA_KIND, KIND_TIMER)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                TIMER_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.cancel(pending)
        }

        fun scheduleDailyCheckIn(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val userName = prefs.getString("user_name", "Yaar")?.ifBlank { "Yaar" } ?: "Yaar"
            val charName = com.pocketdost.kiki.model.CharacterRegistry
                .byId(prefs.getString("active_character_id", "kiki"))
                .displayName

            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis() + 60_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
                putExtra(EXTRA_KIND, KIND_CHECKIN)
                putExtra(EXTRA_TITLE, "Oye $userName, $charName here!")
                putExtra(EXTRA_LABEL, "Kaisa raha aaj ka din? Chalo 2 minute baat karte hain.")
            }
            val pending = PendingIntent.getBroadcast(
                context,
                CHECKIN_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pending)
        }
    }
}
