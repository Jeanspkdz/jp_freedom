package com.jp.freedom.data

import com.jp.freedom.domain.SessionTaskSnapshot
import org.json.JSONArray
import org.json.JSONObject

internal object SessionSyncJson {
    fun encodeTasks(tasks: List<SessionTaskSnapshot>) = JSONArray().apply {
        tasks.forEach { put(JSONObject().put("taskId", it.taskId).put("title", it.title)) }
    }

    fun decodeTasks(session: JSONObject): List<SessionTaskSnapshot>? {
        if (!session.has("selectedTasks") || session.isNull("selectedTasks")) return null
        val tasks = session.optJSONArray("selectedTasks") ?: return emptyList()
        return buildList {
            for (index in 0 until tasks.length()) {
                val task = tasks.getJSONObject(index)
                add(SessionTaskSnapshot(task.getString("taskId"), task.getString("title")))
            }
        }
    }

    fun boundedTaskName(taskName: String): String {
        if (taskName.length <= 200) return taskName
        var end = 200
        if (taskName[end - 1].isHighSurrogate() && taskName[end].isLowSurrogate()) end--
        return taskName.substring(0, end)
    }
}
