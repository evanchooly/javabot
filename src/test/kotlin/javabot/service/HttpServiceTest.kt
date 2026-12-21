package javabot.service

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.util.zip.GZIPOutputStream
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class HttpServiceTest {
    private val server =
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

    @AfterEach
    fun stop() {
        server.stop(0)
    }

    @Test
    fun cutsOffAReplyThatIsTooBigOnceUnzipped() {
        assertEquals(MAX_RESPONSE_BYTES.toInt(), get("é".repeat(3 * 1024 * 1024)).length)
    }

    @Test
    fun returnsASmallerReplyWhole() {
        val page = "<title>Café</title>" + " ".repeat(900 * 1024) + "</html>"

        assertEquals(page, get(page))
    }

    @Test
    fun doesNotConnectToAPrivateAddress() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { private ->
            for (host in listOf("localhost", "127.0.0.1")) {
                assertThrows(IOException::class.java) {
                    HttpService().get("http://$host:${private.localPort}/")
                }
            }
            assertNoConnection(private)
        }
    }

    @Test
    fun checksTheTargetOfARedirect() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { private ->
            var redirected = false
            server.createContext("/") {
                redirected = true
                it.responseHeaders.add("Location", "http://localhost:${private.localPort}/")
                it.sendResponseHeaders(302, -1)
                it.close()
            }
            server.start()
            val onlyTheFirst =
                object : HttpService() {
                    override fun mayFetch(address: InetAddress) = !redirected
                }

            assertThrows(IOException::class.java) {
                onlyTheFirst.get("http://localhost:${server.address.port}/")
            }
            assertTrue(redirected)
            assertNoConnection(private)
        }
    }

    private fun assertNoConnection(socket: ServerSocket) {
        socket.soTimeout = 200
        assertThrows(SocketTimeoutException::class.java) { socket.accept() }
    }

    @ParameterizedTest
    @CsvSource(
        "127.0.0.1, false",
        "10.1.2.3, false",
        "172.16.0.1, false",
        "192.168.1.1, false",
        "169.254.169.254, false",
        "100.64.0.1, false",
        "0.0.0.0, false",
        "0.1.2.3, false",
        "224.0.0.1, false",
        "::1, false",
        "::ffff:127.0.0.1, false",
        "fe80::1, false",
        "fd00::1, false",
        "8.8.8.8, true",
        "100.128.0.1, true",
        "172.32.0.1, true",
        "2606:4700::1111, true",
    )
    fun knowsPublicAddresses(address: String, public: Boolean) {
        assertEquals(public, InetAddress.getByName(address).isPublic())
    }

    private class LocalHttpService : HttpService() {
        override fun mayFetch(address: InetAddress) = true
    }

    /** Serves the page zipped and in Latin-1, where each character is one byte. */
    private fun get(page: String): String {
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Content-Type", "text/html; charset=ISO-8859-1")
            exchange.responseHeaders.add("Content-Encoding", "gzip")
            exchange.sendResponseHeaders(200, 0)
            try {
                GZIPOutputStream(exchange.responseBody).use {
                    it.write(page.toByteArray(Charsets.ISO_8859_1))
                }
            } catch (ignored: IOException) {
                // the client hangs up once it has read enough
            }
        }
        server.start()
        return LocalHttpService().get("http://localhost:${server.address.port}/")
    }
}
