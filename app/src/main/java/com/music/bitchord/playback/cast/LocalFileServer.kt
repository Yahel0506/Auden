package com.music.bitchord.playback.cast

import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Hands the phone's own audio files to a receiver on the same network, which can only play what it can fetch over
 * HTTP. It answers for the files published to it and nothing else, each under an address nobody can guess, and
 * only between the first [publish] and [stop].
 */
internal class LocalFileServer {

    /** A file as served: [open] yields its bytes from [offset] on. */
    class Source(val size: Long, val mimeType: String, val open: (offset: Long) -> InputStream)

    private val sources = ConcurrentHashMap<String, Source>()
    private val tokens = ConcurrentHashMap<String, String>()
    private val random = SecureRandom()
    private var socket: ServerSocket? = null

    /** The address of [source] on [host]; the same [key] keeps the same address until [stop]. */
    @Synchronized
    fun publish(host: InetAddress, key: String, source: Source): String {
        val server = socket?.takeIf { !it.isClosed && it.inetAddress == host } ?: listen(host)
        val token = tokens.getOrPut(key) {
            ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
        }
        sources[token] = source
        val name = host.hostAddress.orEmpty().let { if (':' in it) "[$it]" else it }
        return "http://$name:${server.localPort}/$token"
    }

    @Synchronized
    fun stop() {
        runCatching { socket?.close() }
        socket = null
        sources.clear()
        tokens.clear()
    }

    private fun listen(host: InetAddress): ServerSocket {
        runCatching { socket?.close() }
        val server = ServerSocket(0, BACKLOG, host)
        socket = server
        val workers = Executors.newCachedThreadPool { task -> Thread(task, "cast-file").apply { isDaemon = true } }
        Thread({
            while (!server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: continue
                // A receiver that leaves in the middle of a file is ordinary, not a failure.
                workers.execute { runCatching { client.use(::answer) } }
            }
            workers.shutdown()
        }, "cast-files").apply { isDaemon = true }.start()
        return server
    }

    private fun answer(client: Socket) {
        client.soTimeout = REQUEST_TIMEOUT_MS
        val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val request = reader.readLine()?.split(' ') ?: return
        var range: String? = null
        var lines = 0
        while (true) {
            val line = reader.readLine()
            if (line.isNullOrEmpty() || ++lines > MAX_HEADERS) break
            if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(':').trim()
        }
        val method = request.getOrNull(0)
        val out = client.getOutputStream()
        fun head(status: String, vararg headers: String) {
            val text = (listOf("HTTP/1.1 $status") + headers + "Access-Control-Allow-Origin: *" + "Connection: close")
                .joinToString("\r\n", postfix = "\r\n\r\n")
            out.write(text.toByteArray(Charsets.ISO_8859_1))
        }
        val source = request.getOrNull(1)?.removePrefix("/")?.let(sources::get)
        if (source == null || (method != "GET" && method != "HEAD")) {
            head("404 Not Found", "Content-Length: 0")
            return
        }
        val wanted = bytesAsked(range, source.size)
        if (wanted == null) {
            head("416 Range Not Satisfiable", "Content-Range: bytes */${source.size}", "Content-Length: 0")
            return
        }
        val length = wanted.last - wanted.first + 1
        val headers = mutableListOf(
            "Content-Type: ${source.mimeType}",
            "Content-Length: $length",
            "Accept-Ranges: bytes",
        )
        if (range != null) headers += "Content-Range: bytes ${wanted.first}-${wanted.last}/${source.size}"
        head(if (range != null) "206 Partial Content" else "200 OK", *headers.toTypedArray())
        if (method == "HEAD") return
        source.open(wanted.first).use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            var left = length
            while (left > 0) {
                val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (read < 0) break
                out.write(buffer, 0, read)
                left -= read
            }
        }
        out.flush()
    }

    companion object {
        private const val BACKLOG = 8
        private const val REQUEST_TIMEOUT_MS = 15_000
        private const val MAX_HEADERS = 64
        private const val BUFFER_BYTES = 64 * 1024

        /**
         * The bytes a Range header asks of a file of [size]: all of it without one (or with one not understood),
         * null when it asks for nothing the file has.
         */
        fun bytesAsked(header: String?, size: Long): LongRange? {
            val all = 0L..size - 1
            val spec = header?.takeIf { it.startsWith("bytes=") && ',' !in it }?.removePrefix("bytes=") ?: return all
            val from = spec.substringBefore('-').trim().toLongOrNull()
            val to = spec.substringAfter('-', "").trim().toLongOrNull()
            return when {
                from != null -> if (from >= size || (to != null && to < from)) null else from..minOf(to ?: all.last, all.last)
                to != null -> if (to <= 0) null else maxOf(0L, size - to)..all.last
                else -> all
            }
        }
    }
}
