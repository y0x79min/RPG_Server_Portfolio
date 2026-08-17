package com.example.sms

import android.content.Context
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class QueueSender(context: Context) {

    private val store = SmsStore(context.applicationContext)

    private val serverUrl = BuildConfig.CASHWEB_URL

    fun sendOnce(): Boolean {
        val item = store.pollQueue() ?: return false

        if (serverUrl.isBlank() || serverUrl.contains("CHANGE_ME")) {
            store.markFailed(item, "Cashweb URL is not configured")
            return false
        }

        try {
            val conn = URL(serverUrl).openConnection() as HttpURLConnection

            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(item.payload)
                writer.flush()
            }

            val code = conn.responseCode
            val responseText = try {
                if (code in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                }
            } catch (_: Exception) {
                ""
            }

            conn.disconnect()

            if (code in 200..299 || responseText.contains("이미처리") || responseText.contains("already", true)) {
                store.markProcessed(item, "HTTP $code $responseText")
                return true
            }

            store.markFailed(item, "HTTP $code $responseText")
            return false

        } catch (e: Exception) {
            store.markFailed(item, e.javaClass.simpleName + ": " + (e.message ?: "unknown"))
            return false
        }
    }

    fun sendQueueForLimit(maxCount: Int = 10): Int {
        var success = 0

        repeat(maxCount) {
            val sent = sendOnce()
            if (sent) {
                success++
            } else {
                return success
            }
        }

        return success
    }
}
