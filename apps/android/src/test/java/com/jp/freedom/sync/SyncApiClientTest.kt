package com.jp.freedom.sync

import com.jp.freedom.domain.AccessProfile
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.SessionTaskSnapshot
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import java.net.ServerSocket
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SyncApiClientTest {
    @Test
    fun publicSessionTransportRoundTripKeepsAreaAndEveryTaskSnapshot() {
        val session = StudyTimerSession.start(
            "Read", Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS, Instant.parse("2026-11-05T10:00:00Z"),
        ).copy(
            taskId = "task-1", taskName = "Read", focusAreaId = "math",
            selectedTasks = listOf(SessionTaskSnapshot("task-1", "Read"), SessionTaskSnapshot("task-2", "Practice")),
            completedTaskIds = setOf("task-2"),
        )
        val capturedRequest = AtomicReference<JSONObject>()
        val putServer = oneShotServer(JSONObject().put("revision", 2).toString()) { body -> capturedRequest.set(JSONObject(body)) }
        val client = SyncApiClient(putServer.url, "write-token")

        client.putStudySession(1, session)
        putServer.await()

        val wireSession = capturedRequest.get().getJSONObject("session")
        assertEquals("math", wireSession.getString("focusAreaId"))
        assertEquals(2, wireSession.getJSONArray("selectedTasks").length())

        val getServer = oneShotServer(
            JSONObject().put("revision", 2).put("session", wireSession).toString(),
        )
        val received = SyncApiClient(getServer.url, "write-token").getStudySession().session
        getServer.await()

        assertNotNull(received)
        assertEquals("math", received?.focusAreaId)
        assertEquals(session.selectedTasks, received?.selectedTasks)
        assertEquals(session.completedTaskIds, received?.completedTaskIds)
        assertEquals(AccessProfile.ESSENTIALS_ONLY, received?.accessProfile)
    }

    private fun oneShotServer(responseBody: String, onRequest: (String) -> Unit = {}): OneShotServer {
        val socket = ServerSocket(0)
        val worker = Thread {
            socket.accept().use { client ->
                val input = client.getInputStream()
                val headerBytes = ArrayList<Byte>()
                var marker = ""
                while (marker != "\r\n\r\n") {
                    val byte = input.read()
                    if (byte < 0) error("Request ended before headers completed")
                    headerBytes += byte.toByte()
                    marker = (marker + byte.toChar()).takeLast(4)
                }
                val headers = headerBytes.toByteArray().toString(Charsets.ISO_8859_1)
                val contentLength = Regex("(?im)^Content-Length: (\\d+)$").find(headers)?.groupValues?.get(1)?.toInt() ?: 0
                val body = ByteArray(contentLength)
                var offset = 0
                while (offset < body.size) {
                    val count = input.read(body, offset, body.size - offset)
                    if (count < 0) error("Request body ended early")
                    offset += count
                }
                onRequest(body.toString(Charsets.UTF_8))
                val bytes = responseBody.toByteArray(Charsets.UTF_8)
                client.getOutputStream().apply {
                    write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(bytes)
                    flush()
                }
            }
            socket.close()
        }
        worker.start()
        return OneShotServer("http://127.0.0.1:${socket.localPort}/v1/snapshot", worker)
    }

    private data class OneShotServer(val url: String, private val worker: Thread) {
        fun await() = worker.join(5_000).also { check(!worker.isAlive) { "HTTP test server did not finish" } }
    }
}
