package com.chad.pianokit

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper

class PracticeTrackingService : Service() {
    private val tracking get() = (application as PracticeApplication).tracking
    private val notifications get() = getSystemService(NotificationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var foreground = false
    private val refreshNotification = object : Runnable {
        override fun run() {
            tracking.practice.refresh()
            notifications.notify(NOTIFICATION_ID, notification())
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            tracking.stopInBackground()
            finishTracking()
            return START_NOT_STICKY
        }
        tracking.serviceStarted(this)
        if (!foreground) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Practice tracking", NotificationManager.IMPORTANCE_LOW),
            )
            val notice = notification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIFICATION_ID, notice)
            }
            foreground = true
            handler.postDelayed(refreshNotification, 60_000)
        }
        if (tracking.midi.deviceNames.isEmpty()) finishTracking()
        return START_NOT_STICKY
    }

    internal fun finishTracking() {
        handler.removeCallbacks(refreshNotification)
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(refreshNotification)
        tracking.serviceDestroyed(this)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val devices = tracking.midi.deviceNames
        val device = devices.firstOrNull()?.let { if (devices.size > 1) "$it +${devices.size - 1}" else it }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, PracticeTrackingService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tab_chords)
            .setContentTitle(if (device == null) "Tracking practice" else "Tracking practice · $device")
            .setContentText("Today: ${practiceDuration(tracking.practice.summary.today.millis)}")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "practice_tracking"
        const val NOTIFICATION_ID = 1
        const val STOP = "com.chad.pianokit.STOP_BACKGROUND_PRACTICE"
    }
}
