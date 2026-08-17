package com.example.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony

class SmsScanner(private val context: Context) {

    private val store = SmsStore(context.applicationContext)

    private val targetSenderDigits = "15221000"
    private val wonRegex = Regex("""[\d,]+원""")

    fun scanNewSmsAfterDelay(
        delayMillis: Long = 3000L,
        onDone: ((Int) -> Unit)? = null,
        onError: ((Exception) -> Unit)? = null
    ) {
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                val added = scanNewSms()
                onDone?.invoke(added)
            } catch (e: Exception) {
                onError?.invoke(e)
            }
        }, delayMillis)
    }

    fun scanNewSms(): Int {
        if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            store.addQueueLog("SMS 읽기 권한 없음")
            return 0
        }

        val snapshot = store.loadSnapshot()
        val lastId = snapshot.lastSmsId

        val uri: Uri = Telephony.Sms.CONTENT_URI

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        val selection = "${Telephony.Sms._ID} > ?"
        val args = arrayOf(lastId.toString())
        val sortOrder = "${Telephony.Sms._ID} ASC"

        var added = 0
        var maxId = lastId
        var maxDate = snapshot.lastSmsDate

        context.contentResolver.query(uri, projection, selection, args, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addressCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val date = cursor.getLong(dateCol)
                val address = cursor.getString(addressCol) ?: ""
                val body = cursor.getString(bodyCol) ?: ""

                if (id > maxId) {
                    maxId = id
                    maxDate = date
                }

                if (!isTargetSender(address)) continue
                if (!wonRegex.containsMatchIn(body)) continue

                val smsKey = "${id}_${date}"

                val payload = """
SMS_DB_ID=$id
SMS_DATE_RAW=$date

$body
                """.trimIndent()

                val item = SmsItem(
                    id = id,
                    date = date,
                    address = address,
                    body = body,
                    hash = smsKey,
                    payload = payload,
                    queuedAt = System.currentTimeMillis()
                )

                if (store.addQueue(item)) {
                    added++
                }
            }
        }

        store.updateCursor(maxDate, maxId)

        if (added > 0) {
            store.addQueueLog("스캔 완료: 새 문자 ${added}개 큐 추가")
        }

        return added
    }

    private fun isTargetSender(address: String): Boolean {
        val digits = address.filter { it.isDigit() }

        return digits == targetSenderDigits ||
                digits.endsWith(targetSenderDigits) ||
                digits.endsWith("8215221000")
    }
}