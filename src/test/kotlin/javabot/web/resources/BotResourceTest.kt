package javabot.web.resources

import io.quarkus.test.common.http.TestHTTPResource
import io.quarkus.test.junit.QuarkusTest
import java.io.File
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import javabot.BaseTest
import javabot.model.Factoid
import javabot.model.Logs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class BotResourceTest : BaseTest() {

    @TestHTTPResource("/") lateinit var baseUri: URI

    private val client = HttpClient.newHttpClient()

    private fun get(path: String): HttpResponse<String> {
        val request = HttpRequest.newBuilder(baseUri.resolve(path)).GET().build()
        return client.send(request, HttpResponse.BodyHandlers.ofString())
    }

    @Test
    fun badFactoidSearch() {
        val response =
            get(
                "/factoids?name=Diet&value=rgnbxmj29.298%2C+%3Ca+href%3D%22http%3A%2F%2F123diet-guide" +
                    ".com%2F%22%3EDiet%3C%2Fa%3E%2C+SqfUNDm%2C+%5Burl%3Dhttp%3A%2F%2F123diet-guide.com%2F%5DDiet%5B%2Furl%5D%2C" +
                    "+vOJHJvT%2C+http%3A%2F%2F123diet-guide.com%2F+Diet%2C+CbJjvVt.&userName=Diet"
            )
        assertEquals(200, response.statusCode())
    }

    @Test
    fun badLogsDate() {
        val response = get("/logs/%23%23java/2011-11-0")
        assertEquals(200, response.statusCode())
    }

    @Test
    fun pagesAreRendered() {
        for (path in listOf("/", "/factoids", "/karma", "/changes", "/logs/%23jbunittest/today")) {
            val response = get(path)
            assertEquals(200, response.statusCode(), path)
            assertTrue(response.body().contains("<h1>Javabot</h1>"), "$path: ${response.body()}")
            assertTrue(response.body().trim().endsWith("</html>"), "$path: ${response.body()}")
        }
    }

    @Test
    fun scriptsAndStylesExist() {
        val assets =
            Regex("""<(?:script|link)[^>]*(?:src|href)=["'](/[^"']+)""")
                .findAll(get("/").body())
                .map { it.groupValues[1] }
                .toList()
        assertEquals(5, assets.size, "$assets")
        assets.forEach { assertEquals(200, get(it).statusCode(), it) }
    }

    @Test
    fun missingPageIs404() {
        val response = get("/nosuchpage")
        assertEquals(404, response.statusCode())
        assertTrue(response.body().contains("error-image"), response.body())
    }

    @Test
    fun factoidThatWasNeverUsed() {
        val factoid = Factoid("never used", "value", "someone")
        datastore.save(factoid)
        try {
            val response = get("/factoids?name=never%20used")
            assertEquals(200, response.statusCode())
            assertTrue(response.body().contains("never used"), response.body())
        } finally {
            datastore.delete(factoid)
        }
    }

    @Test
    fun accentsAndQuotesSurvive() {
        val text = "\u201csmart\u201d caf\u00e9 \u65e5\u672c"
        logsDao.logMessage(Logs.Type.MESSAGE, TEST_CHANNEL, TEST_USER, text)
        // the client decodes the page with the charset from the header, as a browser does
        assertTrue(get("/logs/%23jbunittest/today").body().contains(text))
        for (path in listOf("/", "/index", "/factoids", "/karma", "/changes")) {
            val type = get(path).headers().firstValue("Content-Type").get()
            assertTrue(type.endsWith("charset=UTF-8", true), "$path: $type")
        }
    }

    @Test
    fun textFromIrcIsEscaped() {
        val script = "<script>alert(1)</script>"
        val factoid = Factoid("escape test", script, script)
        datastore.save(factoid)
        logsDao.logMessage(
            Logs.Type.MESSAGE,
            TEST_CHANNEL,
            TEST_USER,
            "$script http://a.com/?$script",
        )
        logsDao.logMessage(Logs.Type.ACTION, TEST_CHANNEL, TEST_USER, script)
        logsDao.logMessage(
            Logs.Type.MESSAGE,
            TEST_CHANNEL,
            TEST_USER,
            "http://a.com/\"onmouseover=\"alert(1)",
        )
        try {
            for (path in listOf("/factoids?name=escape%20test", "/logs/%23jbunittest/today")) {
                val body = get(path).body()
                assertFalse(body.contains(script), "$path: $body")
                assertTrue(body.contains("&lt;script&gt;"), "$path: $body")
            }
            val logs = get("/logs/%23jbunittest/today").body()
            assertTrue(logs.contains("<a href=\"http://a.com/"), logs)
            assertFalse(logs.contains("\"onmouseover"), logs)
        } finally {
            datastore.delete(factoid)
        }
    }

    @Test
    fun javadocStaysInItsFolder() {
        val file = File("javadoc/bot-resource-test.html")
        file.parentFile.mkdirs()
        file.writeText("some javadoc")
        try {
            val response = get("/javadoc/${file.name}")
            assertEquals("some javadoc", response.body())
            val policy = response.headers().firstValue("Content-Security-Policy").get()
            assertTrue(policy.startsWith("sandbox"), policy)
            assertFalse(policy.contains("allow-same-origin"), policy)
            assertEquals(
                "text/html",
                response.headers().firstValue("Content-Type").get().substringBefore(";"),
            )
            for (path in
                listOf(
                    "//../pom.xml",
                    "/../pom.xml",
                    "/%2e%2e/pom.xml",
                    "/%2e%2e%2fpom.xml",
                    "/",
                )) {
                val raw = rawGet("/javadoc$path")
                assertTrue(raw.startsWith("HTTP/1.1 4"), "$path: ${raw.take(200)}")
                assertFalse(raw.contains("<artifactId>"), path)
            }
        } finally {
            file.delete()
            file.parentFile.delete()
        }
    }

    /** HTTP clients tidy up the path before sending it, so write the request by hand. */
    private fun rawGet(path: String): String =
        Socket(baseUri.host, baseUri.port).use {
            it.getOutputStream()
                .write(
                    "GET $path HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                        .toByteArray()
                )
            it.getInputStream().readBytes().decodeToString()
        }
}
