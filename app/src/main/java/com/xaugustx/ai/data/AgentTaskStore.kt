package com.xaugustx.ai.data

import com.xaugustx.ai.agent.AgentReminder
import com.xaugustx.ai.agent.AgentTask
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Cola persistente local del Agente-Oracle: `files/agent_queue.json` y
 * recordatorios en `files/agent_reminders.json` (almacenamiento interno
 * privado, sin backup, sin red salvo endpoint MCP/OCI configurados).
 * Mismo patron atomico (.tmp + rename) que HistoryStore.
 */
class AgentTaskStore(
    private val queueFile: File,
    private val remindersFile: File,
) {
    constructor(filesDir: File) : this(File(filesDir, "agent_queue.json"), File(filesDir, "agent_reminders.json"))

    @Synchronized
    fun loadTasks(): List<AgentTask> {
        if (!queueFile.isFile) return emptyList()
        return try {
            val arr = JSONArray(queueFile.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                fun strList(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return List(a.length()) { a.optString(it) }
                }
                val callsArr = o.optJSONArray("mcpCalls") ?: JSONArray()
                val calls = List(callsArr.length()) { j ->
                    val c = callsArr.getJSONObject(j)
                    com.xaugustx.ai.agent.McpCallEvidence(
                        tool = c.optString("tool"),
                        paramsSummary = c.optString("params"),
                        mode = c.optString("mode"),
                        resultSummary = c.optString("result"),
                        timestampMs = c.optLong("ts", 0L),
                    )
                }
                AgentTask(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    query = o.optString("query"),
                    isDemo = o.optBoolean("isDemo", false),
                    sendToOracle = o.optBoolean("sendToOracle", false),
                    route = o.optString("route", "LOCAL"),
                    status = o.optString("status", "QUEUED"),
                    createdMs = o.optLong("created", 0L),
                    updatedMs = o.optLong("updated", 0L),
                    governorReason = o.optString("governorReason"),
                    answer = o.optString("answer"),
                    answerKind = o.optString("answerKind"),
                    checklist = strList("checklist"),
                    nextStep = o.optString("nextStep"),
                    citedSourceIds = strList("citedSourceIds"),
                    validatorVerdict = o.optString("validatorVerdict"),
                    validatorReason = o.optString("validatorReason"),
                    revisionNote = o.optString("revisionNote"),
                    mcpCalls = calls,
                    reminderText = o.optString("reminderText"),
                    reminderCreated = o.optBoolean("reminderCreated", false),
                )
            }.sortedBy { it.createdMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveTasks(tasks: List<AgentTask>) {
        val arr = JSONArray()
        for (t in tasks) {
            val o = JSONObject()
            o.put("id", t.id); o.put("title", t.title); o.put("query", t.query)
            o.put("isDemo", t.isDemo); o.put("sendToOracle", t.sendToOracle)
            o.put("route", t.route); o.put("status", t.status)
            o.put("created", t.createdMs); o.put("updated", t.updatedMs)
            o.put("governorReason", t.governorReason); o.put("answer", t.answer)
            o.put("answerKind", t.answerKind)
            o.put("checklist", JSONArray(t.checklist))
            o.put("nextStep", t.nextStep)
            o.put("citedSourceIds", JSONArray(t.citedSourceIds))
            o.put("validatorVerdict", t.validatorVerdict); o.put("validatorReason", t.validatorReason)
            o.put("revisionNote", t.revisionNote)
            val calls = JSONArray()
            for (c in t.mcpCalls) {
                val co = JSONObject()
                co.put("tool", c.tool); co.put("params", c.paramsSummary)
                co.put("mode", c.mode); co.put("result", c.resultSummary); co.put("ts", c.timestampMs)
                calls.put(co)
            }
            o.put("mcpCalls", calls)
            o.put("reminderText", t.reminderText); o.put("reminderCreated", t.reminderCreated)
            arr.put(o)
        }
        writeAtomic(queueFile, arr.toString())
    }

    @Synchronized
    fun upsert(task: AgentTask): List<AgentTask> {
        val next = loadTasks().filter { it.id != task.id } + task
        saveTasks(next)
        return next.sortedBy { it.createdMs }
    }

    /** Crea el recordatorio local de la tarea si aun no existe (sin alarma exacta ni permisos fragiles). */
    @Synchronized
    fun ensureReminder(task: AgentTask): List<AgentReminder> {
        val current = loadReminders()
        if (task.reminderText.isBlank() || current.any { it.taskId == task.id }) return current
        val next = current + AgentReminder(taskId = task.id, text = task.reminderText)
        val arr = JSONArray()
        for (r in next) {
            val o = JSONObject()
            o.put("id", r.id); o.put("taskId", r.taskId); o.put("text", r.text); o.put("created", r.createdMs)
            arr.put(o)
        }
        writeAtomic(remindersFile, arr.toString())
        return next
    }

    @Synchronized
    fun loadReminders(): List<AgentReminder> {
        if (!remindersFile.isFile) return emptyList()
        return try {
            val arr = JSONArray(remindersFile.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                AgentReminder(o.optString("id"), o.optString("taskId"), o.optString("text"), o.optLong("created", 0L))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAtomic(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(file)
    }
}
