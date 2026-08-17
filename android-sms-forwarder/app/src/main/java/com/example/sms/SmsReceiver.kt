package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != "android.provider.Telephony.SMS_RECEIVED") return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val store = SmsStore(appContext)

        store.addQueueLog("SMS 수신 감지: 3초 후 DB 스캔 예약")

        SmsScanner(appContext).scanNewSmsAfterDelay(
            delayMillis = 3000L,
            onDone = { added ->
                try {
                    store.addQueueLog("SMS 수신 3초 후 스캔 완료: ${added}개 추가")

                    val sent = QueueSender(appContext).sendQueueForLimit()
                    store.addQueueLog("SMS 수신 후 즉시 전송 시도 완료: ${sent}개 성공")
                } catch (e: Exception) {
                    store.addQueueLog(
                        "SMS 수신 후 즉시 전송 오류: ${e.message ?: e.javaClass.simpleName}"
                    )
                } finally {
                    pendingResult.finish()
                }
            },
            onError = { e ->
                store.addQueueLog(
                    "SMS 수신 3초 후 스캔 오류: ${e.message ?: e.javaClass.simpleName}"
                )
                pendingResult.finish()
            }
        )
    }
}