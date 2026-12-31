package com.music.bitchord.data

import java.io.IOException

/**
 * Whether the app is in offline mode, as far as the shared code is concerned: the app sets [offline] to its own
 * state, and the shared HTTP client refuses to open a connection to the internet while it says so — failing at once with
 * [OfflineException] instead of waiting out a timeout on a network that will not answer.
 */
object NetworkGate {
    @Volatile
    var offline: () -> Boolean = { false }
}

/** A request not sent because the app is offline. A transport failure that is not worth retrying. */
class OfflineException : IOException("Offline mode")

/**
 * Whether [host] is on the listener's own network (a WebDAV server at home, say), which needs no internet: a loopback,
 * private or link-local address, or a name that only a local network resolves.
 */
fun isOwnNetworkHost(host: String): Boolean {
    val name = host.trim().removePrefix("[").removeSuffix("]").removeSuffix(".").lowercase()
    if (name.isEmpty()) return false
    if (':' in name) return name == "::1" || name.startsWith("fc") || name.startsWith("fd") || name.startsWith("fe80:")
    val parts = name.split('.')
    val numbers = parts.map { it.toIntOrNull() }
    if (parts.size == 4 && numbers.all { it != null && it in 0..255 }) {
        val (a, b) = numbers.map { it!! }
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
    }
    return parts.size == 1 || name.endsWith(".local") || name.endsWith(".lan") || name.endsWith(".home.arpa")
}
