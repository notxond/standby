package com.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class RotationMonitorService : Service(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var lastLandscapeState: Boolean? = null
    private var lastChangeAt = 0L

    override fun onCreate() {
        super.onCreate()
        createChannels()
        val notification = buildMonitorNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                MONITOR_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(MONITOR_NOTIFICATION_ID, notification)
        }

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        if (abs(x) < 3.0f && abs(y) < 3.0f) return

        val isLandscape = abs(x) > abs(y)
        val now = System.currentTimeMillis()
        if (lastLandscapeState == isLandscape || now - lastChangeAt < 700L) return
        lastChangeAt = now
        lastLandscapeState = isLandscape

        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (isLandscape) {
            manager.notify(ROTATION_NOTIFICATION_ID, buildLandscapeNotification())
        } else {
            manager.cancel(ROTATION_NOTIFICATION_ID)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(MONITOR_CHANNEL, "rotation monitor", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(ROTATION_CHANNEL, "standby rotation", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun openStandbyPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this, 42, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildMonitorNotification(): Notification =
        NotificationCompat.Builder(this, MONITOR_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("standby rotation monitor")
            .setContentText("watching for landscape rotation")
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun buildLandscapeNotification(): Notification =
        NotificationCompat.Builder(this, ROTATION_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("standby mode detected")
            .setContentText("tap to open standby")
            .setContentIntent(openStandbyPendingIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

    override fun onDestroy() {
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val MONITOR_CHANNEL = "standby_rotation_monitor"
        private const val ROTATION_CHANNEL = "standby_rotation_detected"
        private const val MONITOR_NOTIFICATION_ID = 7101
        private const val ROTATION_NOTIFICATION_ID = 7102
    }
}
