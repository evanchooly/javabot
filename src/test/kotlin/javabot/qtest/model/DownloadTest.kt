package javabot.qtest.model

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.util.UUID
import javabot.model.download
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DownloadTest {
    private val folder = "download-test-${UUID.randomUUID()}"
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)

    @AfterEach
    fun cleanUp() {
        server.stop(0)
        File("downloads/$folder").deleteRecursively()
    }

    @Test
    fun aFailedDownloadIsTriedAgain() {
        var broken = true
        server.createContext("/") {
            if (broken) {
                // promises more than it sends
                it.sendResponseHeaders(200, 100)
                it.responseBody.write("half".toByteArray())
            } else {
                it.sendResponseHeaders(200, 0)
                it.responseBody.write("complete".toByteArray())
            }
            it.close()
        }
        server.start()

        assertThrows(IOException::class.java) { uri("a").download() }
        assertEquals(listOf<String>(), File("downloads/$folder/a").list().orEmpty().toList())

        broken = false
        assertEquals("complete", uri("a").download().readText())
    }

    @Test
    fun sameFileNameInAnotherGroup() {
        server.createContext("/") {
            it.sendResponseHeaders(200, 0)
            it.responseBody.write(it.requestURI.path.toByteArray())
            it.close()
        }
        server.start()
        for (group in listOf("a", "b")) {
            assertEquals("/$folder/$group/core-1.0.jar", uri(group).download().readText())
        }
    }

    @Test
    fun staysInTheDownloadsFolder() {
        for (path in listOf("a/../../pom.xml", "%2e%2e/pom.xml")) {
            assertThrows(IllegalArgumentException::class.java) {
                URI("http://localhost:1/$path").download()
            }
        }
    }

    private fun uri(group: String) =
        URI("http://localhost:${server.address.port}/$folder/$group/core-1.0.jar")
}
