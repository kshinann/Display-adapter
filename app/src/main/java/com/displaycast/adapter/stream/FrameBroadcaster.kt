package com.displaycast.adapter.stream

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One encoded JPEG frame, tagged so collectors can tell a genuinely new frame from a re-emit. */
data class JpegFrame(val sequence: Long, val bytes: ByteArray) {
    // Data class equality on a ByteArray compares references, which would make two distinct frames
    // holding the same array look equal; sequence is the real identity, so compare on that alone.
    override fun equals(other: Any?): Boolean = other is JpegFrame && other.sequence == sequence
    override fun hashCode(): Int = sequence.hashCode()
}

/**
 * Hands the newest captured frame to every connected HTTP client.
 *
 * Backed by a [StateFlow], which conflates by design: a client that falls behind (slow network,
 * busy browser) simply skips the frames it missed and resumes at the current one, which is exactly
 * the right behaviour for live video -- far better than queueing stale frames it would then have
 * to rush through.
 */
class FrameBroadcaster {

    private val _frames = MutableStateFlow<JpegFrame?>(null)
    val frames: StateFlow<JpegFrame?> = _frames.asStateFlow()

    private val _clientCount = MutableStateFlow(0)
    val clientCount: StateFlow<Int> = _clientCount.asStateFlow()

    private val sequence = AtomicInteger(0)

    fun publish(jpegBytes: ByteArray) {
        _frames.value = JpegFrame(sequence.incrementAndGet().toLong(), jpegBytes)
    }

    fun clientConnected() {
        _clientCount.value = _clientCount.value + 1
    }

    fun clientDisconnected() {
        _clientCount.value = (_clientCount.value - 1).coerceAtLeast(0)
    }

    fun reset() {
        _frames.value = null
        _clientCount.value = 0
    }
}
