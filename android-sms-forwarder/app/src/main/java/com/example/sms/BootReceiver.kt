package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val bootAction = intent?.action ?: return

        if (
            bootAction != Intent.ACTION_BOOT_COMPLETED &&
            bootAction != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            return
        }

        val serviceIntent = Intent(context, SmsForwardService::class.java).apply {
            setAction(SmsForwardService.ACTION_START)
        }

        try {
            context.startForegroundService(serviceIntent)
        } catch (_: Exception) {
            SmsStore(context.applicationContext).addQueueLog("부팅 후 서비스 자동 시작 실패")
        }
    }
}