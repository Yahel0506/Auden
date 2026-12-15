package com.music.bitchord.data.webdav

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * In-memory credentials for [com.music.bitchord.data.Http]'s interceptor.
 *
 * Held outside SharedPreferences so the network layer never touches prefs:
 * [com.music.bitchord.data.settings.AppSettings] publishes here on init and
 * on every WebDAV edit.
 *
 * The credential belongs to one origin (scheme, host and port), not to a host
 * name: the same host on another port or over plain HTTP is another server.
 */
object WebDavAuth {
    /** `scheme://host:port` of the saved server, or null when none is saved. */
    @Volatile var origin: String? = null
    @Volatile var authHeader: String? = null

    /** The origin of [serverUrl] and [header], as WebDavConfig derives them from the saved server. */
    fun update(serverUrl: String?, header: String?) {
        origin = serverUrl?.let { originOf(it) }
        authHeader = header
    }

    /** `scheme://host:port` of [url], with the scheme's default port filled in, or null. */
    fun originOf(url: String): String? = url.trim().toHttpUrlOrNull()?.let { originOf(it) }

    fun originOf(url: HttpUrl): String = originOf(url.scheme, url.host, url.port)

    fun originOf(scheme: String, host: String, port: Int): String =
        "${scheme.lowercase()}://${host.lowercase()}:$port"

    /** Whether a request to [url] may carry the saved credential. */
    fun shouldAuthorize(url: HttpUrl): Boolean = shouldAuthorize(url.scheme, url.host, url.port)

    fun shouldAuthorize(scheme: String, host: String, port: Int): Boolean {
        val expected = origin ?: return false
        val header = authHeader ?: return false
        if (header.isBlank()) return false
        return originOf(scheme, host, port) == expected
    }

    /** [shouldAuthorize] for a URL string; false when it is not an http(s) URL. */
    fun shouldAuthorize(url: String): Boolean =
        url.trim().toHttpUrlOrNull()?.let { shouldAuthorize(it) } ?: false
}
