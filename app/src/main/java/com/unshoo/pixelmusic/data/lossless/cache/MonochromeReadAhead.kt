package com.unshoo.pixelmusic.data.lossless.cache

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.nio.file.Files
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.concurrent.thread

/**
 * One sequential HTTP response, two file descriptors. The loader reads only bytes already
 * published by the writer. It can keep playing through a network stall, or drain the good
 * prefix before Media3 retries a failed request at the exact consumed offset.
 */
@UnstableApi
internal class MonochromeReadAhead(
    private val upstream: DataSource,
    private val file: File,
    private val expected: Long,
    private val limit: () -> Long,
    private val commit: (File, Long) -> Unit,
) : Closeable {
    private val input = Files.newInputStream(file.toPath())
    private val lock = Object()
    private var written = 0L
    private var consumed = 0L
    private var waiting = false
    private var closed = false
    private var finished = false
    private var failure: IOException? = null
    private var uncached: ByteArrayInputStream? = null

    private val worker = thread(name = "MonochromeReadAhead", isDaemon = true) {
        try {
            pump()
        } catch (e: Exception) {
            synchronized(lock) {
                failure = e as? IOException ?: IOException("Stream interrupted", e)
            }
        } finally {
            file.delete() // A successful commit already renamed it. Open readers retain their descriptor.
            val release = synchronized(lock) {
                finished = true
                lock.notifyAll()
                closed
            }
            if (release) runCatching { upstream.close() }
        }
    }

    private fun pump() {
        val buffer = ByteArray(64 * 1024)
        val output = try {
            FileOutputStream(file)
        } catch (_: IOException) {
            uncached = ByteArrayInputStream(ByteArray(0))
            return
        }
        output.use {
            while (true) {
                synchronized(lock) {
                    // Recheck when a preloaded period becomes current or a paused song resumes.
                    while (!closed && !waiting && written - consumed >= limit()) lock.wait(500)
                    if (closed) return
                }
                val count = upstream.read(buffer, 0, buffer.size)
                if (count == C.RESULT_END_OF_INPUT) {
                    if (expected >= 0 && written != expected) {
                        throw EOFException("Monochrome ended at $written of $expected bytes")
                    }
                    break
                }
                if (count == 0) continue
                try {
                    if (written + count > MAX_FILE_BYTES) throw IOException("Read-ahead limit reached")
                    output.write(buffer, 0, count)
                } catch (_: IOException) {
                    // Storage pressure must not discard the chunk already removed from the socket.
                    uncached = ByteArrayInputStream(buffer, 0, count)
                    return
                }
                synchronized(lock) {
                    written += count
                    waiting = false
                    lock.notifyAll()
                }
            }
        }
        if (!synchronized(lock) { closed } && written == expected && written >= 64 * 1024L) {
            runCatching { commit(file, written) }
        }
    }

    fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val available = synchronized(lock) {
            while (!closed && !finished && consumed == written) {
                waiting = true
                lock.notifyAll()
                try {
                    lock.wait()
                } catch (_: InterruptedException) {
                    throw InterruptedIOException()
                }
            }
            if (closed) throw InterruptedIOException()
            minOf(written - consumed, length.toLong()).toInt()
        }
        if (available > 0) {
            val count = input.read(buffer, offset, available)
            if (count <= 0) throw EOFException("Read-ahead file ended early")
            synchronized(lock) {
                consumed += count
                lock.notifyAll()
            }
            return count
        }
        failure?.let { throw it }
        val remaining = uncached ?: return C.RESULT_END_OF_INPUT
        val count = remaining.read(buffer, offset, length)
        return if (count >= 0) count else upstream.read(buffer, offset, length)
    }

    override fun close() {
        val release = synchronized(lock) {
            if (closed) return
            closed = true
            lock.notifyAll()
            finished
        }
        try {
            input.close()
        } finally {
            if (release) upstream.close() else worker.interrupt()
        }
    }

    companion object {
        const val MAX_FILE_BYTES = 256L * 1024 * 1024
        const val METERED_AHEAD_BYTES = 8L * 1024 * 1024
    }
}
