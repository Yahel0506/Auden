package com.music.bitchord.data

import java.net.InetAddress
import java.net.Socket
import java.util.Collections
import java.util.WeakHashMap
import javax.net.SocketFactory

/**
 * The sockets the app's HTTP clients open, so that going offline by hand also ends what is already open: a WebSocket
 * or a download under way never passes the interceptors again. Sockets to the home network are left alone.
 */
object TrackedSockets : SocketFactory() {
    private val open: MutableSet<Socket> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Socket, Boolean>()))

    override fun createSocket(): Socket = track(Socket())

    override fun createSocket(host: String, port: Int): Socket = track(Socket(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        track(Socket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket = track(Socket(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        track(Socket(address, port, localAddress, localPort))

    private fun track(socket: Socket): Socket = socket.also { open.add(it) }

    /** Closes every socket that goes out to the internet, or is still on its way somewhere. */
    fun cutInternet() {
        val sockets = synchronized(open) { open.toList() }
        for (socket in sockets) {
            val address = socket.inetAddress
            if (address != null && isOwnNetworkAddress(address)) continue
            runCatching { socket.close() }
            open.remove(socket)
        }
    }

    private fun isOwnNetworkAddress(address: InetAddress): Boolean =
        address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
            isOwnNetworkHost(address.hostAddress.orEmpty())
}
