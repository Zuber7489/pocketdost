package com.pocketdost.kiki.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.pocketdost.kiki.MainActivity
import com.pocketdost.kiki.R

class KikiLiveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_END_CALL -> {
                onEndCallRequested?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val charName = intent?.getStringExtra(EXTRA_CHARACTER_NAME)?.ifBlank { "Kiki" } ?: "Kiki"
                val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT) ?: "$charName is listening"
                val notification = buildNotification(statusText, charName)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.onFailure {
                    // If OS denies foreground start, avoid crashing the app
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(statusText: String, charName: String): Notification {
        ensureChannel()

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val endIntent = Intent(this, KikiLiveService::class.java).apply {
            action = ACTION_END_CALL
        }
        val endPending = PendingIntent.getService(
            this,
            REQ_END,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val endAction = Notification.Action.Builder(
            null,
            "End Call",
            endPending,
        ).build()

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setSmallIcon(R.drawable.ic_splash_jolly)
            .setContentTitle(statusText)
            .setContentText("Tap to return to $charName")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_CALL)
            .addAction(endAction)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pocket Dost Live Call",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows when your companion is listening in the background"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "kiki_live_channel"
        private const val NOTIFICATION_ID = 7710
        private const val REQ_OPEN = 5101
        private const val REQ_END = 5102
        private const val ACTION_UPDATE = "com.pocketdost.kiki.action.UPDATE_LIVE_NOTIF"
        private const val ACTION_END_CALL = "com.pocketdost.kiki.action.END_LIVE_CALL"
        private const val EXTRA_STATUS_TEXT = "status_text"
        private const val EXTRA_CHARACTER_NAME = "character_name"

        @Volatile
        var onEndCallRequested: (() -> Unit)? = null

        fun startOrUpdate(context: Context, statusText: String, characterName: String = "Kiki") {
            val intent = Intent(context, KikiLiveService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_STATUS_TEXT, statusText)
                putExtra(EXTRA_CHARACTER_NAME, characterName)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, KikiLiveService::class.java))
            }
        }
    }
}
