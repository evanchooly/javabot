package javabot.service

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.zip.GZIPOutputStream
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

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
        return HttpService().get("http://localhost:${server.address.port}/")
    }
}
