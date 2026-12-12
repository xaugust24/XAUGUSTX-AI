package com.xaugustx.ai.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ChatMessage(
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "Conversacion",
    var modelFileName: String = "",
    var mode: String = ConversationMode.NORMAL.name,
    val messages: MutableList<ChatMessage> = mutableListOf(),
    var createdAtMs: Long = System.currentTimeMillis(),
    var updatedAtMs: Long = System.currentTimeMillis(),
) {
    val conversationMode: ConversationMode get() = ConversationMode.fromName(mode)
    val modeLabel: String get() = conversationMode.shortLabel
}

/**
 * Historial 100 % local: un JSON en el almacenamiento interno de la app
 * (`files/history.json`). Sin red, sin backup (allowBackup=false),
 * sin analitica. Borrado total disponible desde la UI.
 */
class HistoryStore(private val file: File) {

    @Synchronized
    fun loadAll(): List<Conversation> {
        if (!file.isFile) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val msgs = mutableListOf<ChatMessage>()
                val ma = o.optJSONArray("messages") ?: JSONArray()
                for (j in 0 until ma.length()) {
                    val m = ma.getJSONObject(j)
                    msgs.add(
                        ChatMessage(
                            role = m.optString("role", "user"),
                            content = m.optString("content", ""),
                            timestampMs = m.optLong("ts", 0L),
                        )
                    )
                }
                Conversation(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    title = o.optString("title", "Conversacion"),
                    modelFileName = o.optString("model", ""),
                    mode = o.optString("mode", ConversationMode.NORMAL.name),
                    messages = msgs,
                    createdAtMs = o.optLong("created", 0L),
                    updatedAtMs = o.optLong("updated", 0L),
                )
            }.sortedByDescending { it.updatedAtMs }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveAll(items: List<Conversation>) {
        val arr = JSONArray()
        for (c in items) {
            val o = JSONObject()
            o.put("id", c.id)
            o.put("title", c.title)
            o.put("model", c.modelFileName)
            o.put("mode", c.mode)
            o.put("created", c.createdAtMs)
            o.put("updated", c.updatedAtMs)
            val ma = JSONArray()
            for (m in c.messages) {
                val mo = JSONObject()
                mo.put("role", m.role)
                mo.put("content", m.content)
                mo.put("ts", m.timestampMs)
                ma.put(mo)
            }
            o.put("messages", ma)
            arr.put(o)
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }

    @Synchronized
    fun upsert(c: Conversation, all: List<Conversation>): List<Conversation> {
        val next = all.filter { it.id != c.id } + c
        saveAll(next)
        return next.sortedByDescending { it.updatedAtMs }
    }

    @Synchronized
    fun delete(id: String, all: List<Conversation>): List<Conversation> {
        val next = all.filter { it.id != id }
        saveAll(next)
        return next
    }

    @Synchronized
    fun clearAll() {
        if (file.exists()) file.delete()
    }
}
