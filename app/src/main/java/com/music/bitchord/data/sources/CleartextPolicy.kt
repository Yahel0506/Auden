package com.music.bitchord.data.sources

import android.security.NetworkSecurityPolicy
import com.music.bitchord.data.sources.module.ModuleSandboxPolicy
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.Inet4Address
import java.net.Inet6Address

/**
 * Whether BitChord may send plain HTTP to [url]: only to a local-network host,
 * in every flavor. The shared client asks this for each redirect hop too.
 */
internal fun cleartextPermitted(url: String): Boolean {
    val host = url.trim().toHttpUrlOrNull()?.host ?: return true
    val platformAllows = runCatching {
        NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host)
    }.getOrDefault(true)
    if (!platformAllows) return false
    return isLocalNetworkHost(host)
}

/** Loopback, RFC1918, CGNAT, IPv6 ULA, and mDNS names; never link-local. */
internal fun isLocalNetworkHost(host: String): Boolean {
    val normalized = host.lowercase().trimEnd('.')
    if (normalized == "localhost" || normalized.endsWith(".localhost")) return true
    if (normalized.endsWith(".local") && ModuleSandboxPolicy.ipLiteral(normalized) == null) return true
    val address = ModuleSandboxPolicy.ipLiteral(normalized) ?: return false
    if (address.isLinkLocalAddress || address.isAnyLocalAddress) return false
    if (address.isLoopbackAddress) return true
    val bytes = address.address
    return when (address) {
        is Inet4Address -> {
            val first = bytes[0].toInt() and 0xff
            val second = bytes[1].toInt() and 0xff
            first == 10 ||
                (first == 172 && second in 16..31) ||
                (first == 192 && second == 168) ||
                (first == 100 && second in 64..127)
        }
        is Inet6Address -> (bytes[0].toInt() and 0xfe) == 0xfc
        else -> false
    }
}
