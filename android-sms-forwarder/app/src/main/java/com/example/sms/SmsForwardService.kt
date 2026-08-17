package com.example.sms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class SmsForwardService : Service() {

    companion object {
        const val ACTION_START = "com.example.sms.action.START"
        const val ACTION_STOP = "com.example.sms.action.STOP"
        const val ACTION_SCAN_NOW = "com.example.sms.action.SCAN_NOW"

        private const val CHANNEL_ID = "sms_forward_service"
        private const val NOTIFICATION_ID = 1001
    }

    private var executor: ScheduledExecutorService? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("SMS 감시 실행 중"))
        startLoops()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SCAN_NOW -> {
                executor?.execute {
                    SmsScanner(applicationContext).scanNewSms()
                    QueueSender(applicationContext).sendQueueForLimit()
                }
            }

            ACTION_START, null -> {
                startLoops()
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        executor?.shutdownNow()
        executor = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startLoops() {
        if (executor != null && executor?.isShutdown == false) return

        executor = Executors.newSingleThreadScheduledExecutor()

        executor?.scheduleWithFixedDelay(
            {
                SmsScanner(applicationContext).scanNewSms()
            },
            0,
            1,
            TimeUnit.MINUTES
        )

        executor?.scheduleWithFixedDelay(
            {
                QueueSender(applicationContext).sendQueueForLimit()
            },
            2,
            5,
            TimeUnit.SECONDS
        )
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)

        val channel = NotificationChannel(
            CHANNEL_ID,
            "SMS Forward Service",
            NotificationManager.IMPORTANCE_LOW
        )

        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SMS 자동 전송")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setOngoing(true)
            .build()
    }
}