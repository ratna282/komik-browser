package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

class ProtectedSocketFactoryTest {
    @Test fun createSocketProtectsSocketBeforeConnect() {
        ServerSocket(0).use { server ->
            val events = mutableListOf<Boolean>()
            val factory = ProtectedSocketFactory { socket ->
                events += socket.isConnected
                true
            }

            factory.createSocket("127.0.0.1", server.localPort).use { client ->
                val accepted = server.accept()
                accepted.close()
                assertTrue(client.isConnected)
            }

            assertEquals(listOf(false), events)
        }
    }

    @Test fun protectorReturningFalseStillConnects() {
        ServerSocket(0).use { server ->
            val factory = ProtectedSocketFactory { false }

            factory.createSocket("127.0.0.1", server.localPort).use { client ->
                val accepted = server.accept()
                accepted.close()
                assertTrue(client.isConnected)
            }
        }
    }

    @Test fun createSocketWithAddressProtectsBeforeConnect() {
        ServerSocket(0).use { server ->
            val connectedAtProtect = mutableListOf<Boolean>()
            val factory = ProtectedSocketFactory { socket ->
                connectedAtProtect += socket.isConnected
                true
            }

            factory.createSocket(InetSocketAddress("127.0.0.1", server.localPort).address, server.localPort).use { client ->
                val accepted = server.accept()
                accepted.close()
                assertTrue(client.isConnected)
            }

            assertEquals(listOf(false), connectedAtProtect)
        }
    }
}
