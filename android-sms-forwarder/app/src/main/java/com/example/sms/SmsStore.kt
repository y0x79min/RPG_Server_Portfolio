package com.example.sms

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SmsStore(context: Context) {

    private val file = File(context.filesDir, "sms_store.json")
    private val lock = Any()

    data class Snapshot(
        val lastSmsDate: Long,
        val lastSmsId: Long,
        val queue: List<SmsItem>,
        val processed: List<SmsItem>,
        val queueLogs: List<String>,
        val processedLogs: List<String>
    )

    fun loadSnapshot(): Snapshot {
        synchronized(lock) {
            val root = readRoot()

            return Snapshot(
                lastSmsDate = root.optLong("lastSmsDate", 0L),
                lastSmsId = root.optLong("lastSmsId", 0L),
                queue = readItems(root.optJSONArray("queue") ?: JSONArray()),
                processed = readItems(root.optJSONArray("processed") ?: JSONArray()),
                queueLogs = readStringList(root.optJSONArray("queueLogs") ?: JSONArray()),
                processedLogs = readStringList(root.optJSONArray("processedLogs") ?: JSONArray())
            )
        }
    }

    fun addQueue(item: SmsItem): Boolean {
        synchronized(lock) {
            val root = readRoot()
            val queue = readItems(root.optJSONArray("queue") ?: JSONArray()).toMutableList()
            val processed = readItems(root.optJSONArray("processed") ?: JSONArray())

            if (queue.any { it.hash == item.hash }) return false
            if (processed.any { it.hash == item.hash }) return false

            queue.add(item)

            root.put("queue", writeItems(queue))
            addLog(root, "queueLogs", "큐 추가: ${item.payload.take(120)}")
            writeRoot(root)
            return true
        }
    }

    fun updateCursor(date: Long, id: Long) {
        synchronized(lock) {
            val root = readRoot()
            val oldDate = root.optLong("lastSmsDate", 0L)
            val oldId = root.optLong("lastSmsId", 0L)

            if (date > oldDate || date == oldDate && id > oldId) {
                root.put("lastSmsDate", date)
                root.put("lastSmsId", id)
                writeRoot(root)
            }
        }
    }

    fun pollQueue(): SmsItem? {
        synchronized(lock) {
            val root = readRoot()
            val queue = readItems(root.optJSONArray("queue") ?: JSONArray())
            return queue.firstOrNull()
        }
    }

    fun markProcessed(item: SmsItem, response: String) {
        synchronized(lock) {
            val root = readRoot()

            val queue = readItems(root.optJSONArray("queue") ?: JSONArray())
                .filterNot { it.hash == item.hash }
                .toMutableList()

            val processed = readItems(root.optJSONArray("processed") ?: JSONArray()).toMutableList()

            if (processed.none { it.hash == item.hash }) {
                processed.add(
                    item.copy(
                        lastError = "",
                        tryCount = item.tryCount
                    )
                )
            }

            while (processed.size > 300) {
                processed.removeAt(0)
            }

            root.put("queue", writeItems(queue))
            root.put("processed", writeItems(processed))

            addLog(root, "processedLogs", "전송완료: ${response.take(80)} / ${item.payload.take(120)}")

            writeRoot(root)
        }
    }

    fun markFailed(item: SmsItem, error: String) {
        synchronized(lock) {
            val root = readRoot()

            val queue = readItems(root.optJSONArray("queue") ?: JSONArray()).toMutableList()
            val idx = queue.indexOfFirst { it.hash == item.hash }

            if (idx >= 0) {
                queue[idx] = queue[idx].copy(
                    tryCount = queue[idx].tryCount + 1,
                    lastError = error
                )
            }

            root.put("queue", writeItems(queue))
            addLog(root, "queueLogs", "전송실패: $error / ${item.payload.take(120)}")
            writeRoot(root)
        }
    }

    fun addQueueLog(text: String) {
        synchronized(lock) {
            val root = readRoot()
            addLog(root, "queueLogs", text)
            writeRoot(root)
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            val root = readRoot()
            root.put("queueLogs", JSONArray())
            root.put("processedLogs", JSONArray())
            writeRoot(root)
        }
    }

    private fun readRoot(): JSONObject {
        if (!file.exists()) {
            return defaultRoot()
        }

        return try {
            JSONObject(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            defaultRoot()
        }
    }

    private fun writeRoot(root: JSONObject) {
        file.writeText(root.toString(2), Charsets.UTF_8)
    }

    private fun defaultRoot(): JSONObject {
        return JSONObject()
            .put("lastSmsDate", 0L)
            .put("lastSmsId", 0L)
            .put("queue", JSONArray())
            .put("processed", JSONArray())
            .put("queueLogs", JSONArray())
            .put("processedLogs", JSONArray())
    }

    private fun addLog(root: JSONObject, key: String, text: String) {
        val arr = root.optJSONArray(key) ?: JSONArray()
        arr.put("${TimeUtil.nowText()}  $text")

        while (arr.length() > 200) {
            arr.remove(0)
        }

        root.put(key, arr)
    }

    private fun readStringList(arr: JSONArray): List<String> {
        val list = ArrayList<String>()
        for (i in 0 until arr.length()) {
            list.add(arr.optString(i))
        }
        return list
    }

    private fun readItems(arr: JSONArray): List<SmsItem> {
        val list = ArrayList<SmsItem>()

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue

            list.add(
                SmsItem(
                    id = o.optLong("id"),
                    date = o.optLong("date"),
                    address = o.optString("address"),
                    body = o.optString("body"),
                    hash = o.optString("hash"),
                    payload = o.optString("payload"),
                    queuedAt = o.optLong("queuedAt"),
                    tryCount = o.optInt("tryCount"),
                    lastError = o.optString("lastError")
                )
            )
        }

        return list
    }

    private fun writeItems(items: List<SmsItem>): JSONArray {
        val arr = JSONArray()

        for (item in items) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("date", item.date)
                    .put("address", item.address)
                    .put("body", item.body)
                    .put("hash", item.hash)
                    .put("payload", item.payload)
                    .put("queuedAt", item.queuedAt)
                    .put("tryCount", item.tryCount)
                    .put("lastError", item.lastError)
            )
        }

        return arr
    }
}