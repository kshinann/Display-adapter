package com.displaycast.adapter.stream

import android.util.Log
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * A minimal HTTP server that publishes the captured screen as Motion JPEG.
 *
 * Written directly on [ServerSocket] rather than pulling in an embedded-server library: the whole
 * surface is two routes, and MJPEG over `multipart/x-mixed-replace` is understood natively by every
 * browser worth targeting, so a dependency would buy nothing here.
 */
class MjpegStreamServer(private val broadcaster: FrameBroadcaster) {

    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null

    /** The port actually bound, or null when the server isn't running. */
    var port: Int? = null
        private set

    /**
     * Binds a port and begins accepting clients.
     *
     * @return the bound port, or null if every candidate port was already taken.
     */
    fun start(): Int? {
        stop()

        val socket = bindFirstAvailablePort() ?: run {
            Log.e(TAG, "No free port in range $PORT_RANGE_START..$PORT_RANGE_END")
            return null
        }
        serverSocket = socket
        port = socket.localPort

        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope
        serverScope.launch { acceptLoop(socket, serverScope) }

        return socket.localPort
    }

    fun stop() {
        scope?.cancel()
        scope = null
        try {
            serverSocket?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Error closing server socket", e)
        }
        serverSocket = null
        port = null
        broadcaster.reset()
    }

    private fun bindFirstAvailablePort(): ServerSocket? {
        for (candidate in PORT_RANGE_START..PORT_RANGE_END) {
            try {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(candidate))
                }
            } catch (e: IOException) {
                // Port taken by another app (or a previous run still winding down); try the next.
            }
        }
        return null
    }

    private fun acceptLoop(socket: ServerSocket, serverScope: CoroutineScope) {
        while (serverScope.isActive) {
            val client = try {
                socket.accept()
            } catch (e: IOException) {
                // Expected on stop(): closing the ServerSocket unblocks accept() by throwing.
                if (serverScope.isActive) Log.w(TAG, "accept() failed", e)
                return
            }
            serverScope.launch { handleClient(client) }
        }
    }

    private suspend fun handleClient(client: Socket) {
        try {
            client.tcpNoDelay = true
            val requestTarget = readRequestTarget(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())

            // Strip any query string; the receiver page appends a cache-busting ?t=... to /stream.
            when (requestTarget?.substringBefore('?')) {
                "/" -> respondWithPage(output)
                "/stream" -> streamFrames(output)
                else -> respondNotFound(output)
            }
        } catch (e: IOException) {
            // Client went away mid-response -- normal when a browser tab closes.
        } finally {
            try {
                client.close()
            } catch (e: IOException) {
                // Nothing useful left to do for a socket we're discarding anyway.
            }
        }
    }

    /** Reads the request line, then drains headers so the client isn't left mid-write. */
    private fun readRequestTarget(input: InputStream): String? {
        val requestLine = readLine(input) ?: return null
        while (true) {
            val header = readLine(input) ?: break
            if (header.isEmpty()) break
        }
        val parts = requestLine.split(' ')
        return if (parts.size >= 2) parts[1] else null
    }

    /**
     * Reads a single CRLF-terminated line as ASCII.
     *
     * Deliberately byte-level rather than a [java.io.BufferedReader]: a reader would over-read into
     * its own buffer, which matters if this server ever grows a route that consumes a request body.
     */
    private fun readLine(input: InputStream): String? {
        val builder = StringBuilder()
        while (true) {
            val byte = input.read()
            if (byte == -1) return if (builder.isEmpty()) null else builder.toString()
            if (byte == '\n'.code) return builder.toString().removeSuffix("\r")
            builder.append(byte.toChar())
            if (builder.length > MAX_REQUEST_LINE_LENGTH) return builder.toString()
        }
    }

    private fun respondWithPage(output: OutputStream) {
        val body = ReceiverPage.html().toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun respondNotFound(output: OutputStream) {
        val header = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private suspend fun streamFrames(output: OutputStream) {
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: multipart/x-mixed-replace; boundary=$BOUNDARY\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Pragma: no-cache\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.flush()

        broadcaster.clientConnected()
        try {
            var lastSequence = -1L
            // collect() runs until the enclosing coroutine is cancelled (it suspends, so stop()
            // unblocks it); an IOException from a vanished client propagates out to handleClient.
            broadcaster.frames.collect { frame ->
                if (frame == null || frame.sequence == lastSequence) return@collect
                lastSequence = frame.sequence
                writeFramePart(output, frame.bytes)
            }
        } finally {
            broadcaster.clientDisconnected()
        }
    }

    private fun writeFramePart(output: OutputStream, jpeg: ByteArray) {
        val partHeader = buildString {
            append("--$BOUNDARY\r\n")
            append("Content-Type: image/jpeg\r\n")
            append("Content-Length: ${jpeg.size}\r\n")
            append("\r\n")
        }
        output.write(partHeader.toByteArray(Charsets.US_ASCII))
        output.write(jpeg)
        output.write(CRLF)
        output.flush()
    }

    companion object {
        private const val TAG = "MjpegStreamServer"
        private const val BOUNDARY = "displaycastframe"
        private const val MAX_REQUEST_LINE_LENGTH = 8 * 1024
        private val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)

        const val PORT_RANGE_START = 8080
        const val PORT_RANGE_END = 8099
    }
}
