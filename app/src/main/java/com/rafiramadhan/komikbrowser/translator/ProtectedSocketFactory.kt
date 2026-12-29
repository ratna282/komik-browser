package com.rafiramadhan.komikbrowser.translator

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory

fun interface SocketProtector {
    fun protect(socket: Socket): Boolean
}

class ProtectedSocketFactory(private val protector: SocketProtector) : SocketFactory() {
    private val delegate: SocketFactory = SocketFactory.getDefault()

    override fun createSocket(): Socket = delegate.createSocket().also { protector.protect(it) }

    override fun createSocket(host: String, port: Int): Socket =
        delegate.createSocket().also { socket ->
            protector.protect(socket)
            socket.connect(InetSocketAddress(host, port))
        }

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        delegate.createSocket().also { socket ->
            protector.protect(socket)
            socket.bind(InetSocketAddress(localHost, localPort))
            socket.connect(InetSocketAddress(host, port))
        }

    override fun createSocket(address: InetAddress, port: Int): Socket =
        delegate.createSocket().also { socket ->
            protector.protect(socket)
            socket.connect(InetSocketAddress(address, port))
        }

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        delegate.createSocket().also { socket ->
            protector.protect(socket)
            socket.bind(InetSocketAddress(localAddress, localPort))
            socket.connect(InetSocketAddress(address, port))
        }
}
