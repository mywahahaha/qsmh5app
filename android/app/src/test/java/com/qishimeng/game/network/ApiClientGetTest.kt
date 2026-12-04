package com.qishimeng.game.network

import com.qishimeng.game.auth.GameInfo
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ApiClientGetTest {
    private val info = GameInfo("channel-fixture", 92, "1.0.2", "token-fixture", "android", "device-fixture", 1, "vertical")

    @Test fun getSendsAllStandardHeadersWithoutBodyOrParametersForBothSchemes() {
        for (scheme in listOf("http", "https")) {
            var captured: ApiRequest? = null
            val client = ApiClient(HttpTransport {
                captured = it
                ApiResponse(204, "")
            })
            val response = client.get("$scheme://example.com/h5_app/activate", info, true)
            val request = checkNotNull(captured)
            assertEquals("GET", request.method)
            assertEquals("$scheme://example.com/h5_app/activate", request.url)
            assertEquals("", request.body)
            assertEquals(mapOf(
                "Gameid" to "92", "Devicecode" to "device-fixture", "Packagecode" to "channel-fixture",
                "Devicetype" to "android", "Accountoken" to "token-fixture", "Gameversion" to "1.0.2",
                "Notchscreen" to "1", "Screenmode" to "vertical"
            ), request.headers)
            assertEquals(204, response.httpStatus)
        }
    }

    @Test fun getRetainsExistingPrivacyHeaderRedaction() {
        var captured: ApiRequest? = null
        ApiClient(HttpTransport { captured = it; ApiResponse(200, "ok") })
            .get("https://example.com/activate", info, false)
        assertEquals("", captured!!.headers["Devicecode"])
        assertEquals("", captured!!.headers["Accountoken"])
    }

    @Test fun nonSuccessfulHttpStatusIsAnErrorRegardlessOfBody() {
        val client = ApiClient(HttpTransport { ApiResponse(503, """{"code":0}""") })
        val error = assertThrows(ApiHttpException::class.java) {
            client.get("https://example.com/activate", info, true)
        }
        assertEquals(503, error.httpStatus)
    }

    @Test fun realHttpTransportSendsGetWithoutRequestBodyAndAcceptsEmptyResponse() {
        ServerSocket(0).use { server ->
            server.soTimeout = 5_000
            val worker = Executors.newSingleThreadExecutor()
            try {
                val received = worker.submit<List<String>> {
                    server.accept().use { socket ->
                        socket.soTimeout = 5_000
                        val reader = socket.getInputStream().bufferedReader()
                        val lines = mutableListOf<String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            lines += line
                        }
                        socket.getOutputStream().write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray())
                        lines
                    }
                }
                val response = ApiClient().get("http://127.0.0.1:${server.localPort}/h5_app/activate", info, true)
                val lines = received.get(5, TimeUnit.SECONDS)
                val headers = lines.drop(1).associate {
                    it.substringBefore(':').lowercase() to it.substringAfter(':').trim()
                }
                assertEquals("GET /h5_app/activate HTTP/1.1", lines.first())
                assertEquals("92", headers["gameid"])
                assertEquals("device-fixture", headers["devicecode"])
                assertEquals("token-fixture", headers["accountoken"])
                assertTrue(headers["content-length"].let { it == null || it == "0" })
                assertFalse(headers.containsKey("transfer-encoding"))
                assertEquals(204, response.httpStatus)
                assertEquals("", response.body)
            } finally { worker.shutdownNow() }
        }
    }

    @Test fun notificationGetDoesNotFollowRedirectOrForwardIdentityHeaders() {
        val server = ServerSocket(0).apply { soTimeout = 5_000 }
        val worker = Executors.newSingleThreadExecutor()
        val count = AtomicInteger()
        try {
            worker.submit {
                while (!server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        socket.soTimeout = 5_000
                        val reader = socket.getInputStream().bufferedReader()
                        while (!reader.readLine().isNullOrEmpty()) { }
                        val response = if (count.incrementAndGet() == 1)
                            "HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:${server.localPort}/other\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        else "HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(response.toByteArray())
                    }
                }
            }
            val error = assertThrows(ApiHttpException::class.java) {
                ApiClient().get("http://127.0.0.1:${server.localPort}/h5_app/activate", info, true)
            }
            assertEquals(302, error.httpStatus)
            assertEquals("固定通知接口不能跟随到第二个地址", 1, count.get())
        } finally {
            server.close()
            worker.shutdownNow()
        }
    }
}
