package com.meld.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

private class JvmDriveLoopbackSession(
    private val server: ServerSocket,
) : DriveLoopbackSession {
    override val redirectUri: String = "http://127.0.0.1:${server.localPort}/callback"

    override suspend fun awaitCode(
        expectedState: String,
        timeoutMs: Long,
    ): String =
        withContext(Dispatchers.IO) {
            server.soTimeout = timeoutMs.toInt().coerceAtLeast(1_000)
            try {
                while (true) {
                    val socket = server.accept()
                    socket.use { client ->
                        val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                        val requestLine = reader.readLine().orEmpty()
                        val path = requestLine.split(' ').getOrNull(1).orEmpty()
                        if (!path.startsWith("/callback")) {
                            writeHttpResponse(client, 404, "Not found")
                            return@use
                        }
                        val query = path.substringAfter('?', "")
                        val params = parseQuery(query)
                        val error = params["error"]
                        if (error != null) {
                            writeHttpResponse(client, 400, "Google Drive sign-in was cancelled ($error). You can close this tab.")
                            throw IllegalStateException("Google OAuth error: $error")
                        }
                        val state = params["state"]
                        if (state != expectedState) {
                            writeHttpResponse(client, 400, "State mismatch. Please retry sign-in from Meldley.")
                            throw IllegalStateException("Google OAuth state mismatch")
                        }
                        val code = params["code"]?.takeIf(String::isNotBlank)
                        if (code == null) {
                            writeHttpResponse(client, 400, "Missing authorization code.")
                            throw IllegalStateException("Missing Google OAuth authorization code")
                        }
                        writeHttpResponse(client, 200, "Signed in to Meldley. You can close this tab and return to the app.")
                        return@withContext code
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                error("Unreachable")
            } finally {
                close()
            }
        }

    override fun close() {
        runCatching { server.close() }
    }

    private fun parseQuery(query: String): Map<String, String> =
        query
            .split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                val value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                key to value
            }.toMap()

    private fun writeHttpResponse(
        client: java.net.Socket,
        status: Int,
        message: String,
    ) {
        val body =
            """<!doctype html><html><body style="font-family:sans-serif;padding:24px;background:#121212;color:#eee;"><h3>Meldley</h3><p>$message</p></body></html>"""
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val statusText = if (status == 200) "OK" else "Bad Request"
        val header =
            "HTTP/1.1 $status $statusText\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        val out = client.getOutputStream()
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.write(bytes)
        out.flush()
    }
}

actual fun startDriveLoopbackServer(): DriveLoopbackSession? =
    runCatching {
        JvmDriveLoopbackSession(ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")))
    }.getOrNull()
