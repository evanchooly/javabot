package javabot.web

import io.dropwizard.Application
import io.dropwizard.setup.Bootstrap
import io.dropwizard.setup.Environment
import io.dropwizard.views.ViewBundle
import java.io.File
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.nio.file.Files
import java.util.EnumSet
import java.util.UUID
import javabot.BaseTest
import javabot.model.Admin
import javabot.web.model.InMemoryUserCache.INSTANCE
import javabot.web.model.User
import javabot.web.resources.AdminResource
import javabot.web.resources.PublicOAuthResource
import javax.servlet.DispatcherType
import org.brickred.socialauth.util.AccessGrant
import org.eclipse.jetty.server.Server
import org.eclipse.jetty.server.ServerConnector
import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNotNull
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.AfterClass
import org.testng.annotations.BeforeClass
import org.testng.annotations.Test

/** Sends real HTTP requests, because both holes came from how the server reads the request. */
class WebSecurityTest : BaseTest() {
    private lateinit var server: Server
    private val client = HttpClient.newHttpClient()
    private val javadocFile = File("javadoc/web-security-test.txt")
    private val port
        get() = (server.connectors[0] as ServerConnector).localPort

    @BeforeClass
    fun startServer() {
        javadocFile.parentFile.mkdirs()
        javadocFile.writeText("some javadoc")
        val config = File.createTempFile("javabot", ".yml")
        config.writeText(
            "server: {type: simple, applicationContextPath: /, adminContextPath: /dw, " +
                "connector: {type: http, port: 0}}"
        )
        TestApplication().run("server", config.path)
        config.delete()
    }

    @AfterClass(alwaysRun = true)
    fun stopServer() {
        // TestNG calls this even when it skipped startServer
        if (!::server.isInitialized) return
        server.stop()
        javadocFile.delete()
        javadocFile.parentFile.delete()
    }

    @Test
    fun anonymousCannotPoseAsAdmin() {
        val victim = Admin("victim", "victim@example.com", "host", false).also { adminDao.save(it) }
        val forged =
            """{"email":"$BOT_EMAIL","openIDIdentifier":"x","OAuthInfo":{},"oauthInfo":{}}"""
        for (method in listOf("GET", "POST")) {
            send(method, "/admin/delete/${victim.id}", json = forged)
            assertNotNull(adminDao.find(victim.id!!), "$method deleted an admin")
        }
        for (path in listOf("", "/config", "/javadoc", "/newChannel", "/edit/${victim.id}")) {
            assertEquals(send("GET", "/admin$path", json = forged).statusCode(), 303, path)
        }
        val form = "ircName=evil&hostName=evil&emailAddress=evil@example.com"
        assertEquals(send("POST", "/admin/add", form = form).statusCode(), 303)
        assertNull(adminDao.getAdminByEmailAddress("evil@example.com"))
        adminDao.delete(victim)
    }

    @Test
    fun nonAdminSessionIsForbidden() {
        val session = login("visitor@example.com")
        assertEquals(send("GET", "/admin/config", session).statusCode(), 403)
        val form = "ircName=evil&hostName=evil&emailAddress=visitor@example.com"
        assertEquals(send("POST", "/admin/add", session, form = form).statusCode(), 403)
        assertNull(adminDao.getAdminByEmailAddress("visitor@example.com"))
    }

    @Test
    fun adminSessionWorks() {
        val session = login(BOT_EMAIL)
        for (path in listOf("", "/config", "/javadoc", "/newChannel")) {
            val response = send("GET", "/admin$path", session)
            assertEquals(response.statusCode(), 200, path)
            assertTrue(response.body().contains("<form"), "$path: ${response.body()}")
            assertFalse(response.body().contains("FreeMarker"), "$path: ${response.body()}")
        }
        val form = "ircName=new&hostName=host&emailAddress=new@example.com"
        assertEquals(send("POST", "/admin/add", session, form = form).statusCode(), 200)
        val added = adminDao.getAdminByEmailAddress("new@example.com")!!
        added.botOwner = false
        adminDao.save(added)

        send("GET", "/admin/delete/${added.id}", session)
        assertNotNull(adminDao.find(added.id!!))
        assertEquals(send("POST", "/admin/delete/${added.id}", session).statusCode(), 200)
        assertNull(adminDao.find(added.id!!))
    }

    @Test
    fun javadocStaysInItsFolder() {
        assertTrue(rawGet("/javadoc/${javadocFile.name}").endsWith("some javadoc"))
        for (path in
            listOf(
                "//../pom.xml",
                "//..//pom.xml",
                "/../pom.xml",
                "/%2e%2e/pom.xml",
                "//../javadoc/../pom.xml",
            )) {
            val response = rawGet("/javadoc$path")
            assertFalse(response.contains("<artifactId>"), path)
        }
        assertTrue(rawGet("/javadoc//../pom.xml").startsWith("HTTP/1.1 404"))
        val link = File(javadocFile.parentFile, "link.txt").toPath()
        Files.createSymbolicLink(link, File("pom.xml").absoluteFile.toPath())
        try {
            assertTrue(rawGet("/javadoc/link.txt").startsWith("HTTP/1.1 404"))
        } finally {
            Files.delete(link)
        }
        assertTrue(rawGet("/javadoc/").startsWith("HTTP/1.1 404"))
    }

    @Test
    fun otherSitesCannotUseTheSessionCookie() {
        val user = User(UUID.randomUUID(), BOT_EMAIL, BOT_EMAIL, AccessGrant())
        val cookie = injector.getInstance(PublicOAuthResource::class.java).sessionCookie(user)
        assertTrue(
            cookie.startsWith("${JavabotConfiguration.SESSION_TOKEN_NAME}=${user.sessionToken};")
        )
        assertTrue(cookie.endsWith("HttpOnly;SameSite=Lax"), cookie)
    }

    private fun login(email: String): String {
        val user = User(UUID.randomUUID(), email, email, AccessGrant())
        INSTANCE.put(user)
        return user.sessionToken.toString()
    }

    private fun send(
        method: String,
        path: String,
        session: String? = null,
        json: String? = null,
        form: String? = null,
    ): HttpResponse<String> {
        val body = (json ?: form)?.let { BodyPublishers.ofString(it) } ?: BodyPublishers.noBody()
        val request =
            HttpRequest.newBuilder(URI("http://localhost:$port$path")).method(method, body)
        json?.let { request.header("Content-Type", "application/json") }
        form?.let { request.header("Content-Type", "application/x-www-form-urlencoded") }
        session?.let { request.header("Cookie", "${JavabotConfiguration.SESSION_TOKEN_NAME}=$it") }
        return client.send(request.build(), BodyHandlers.ofString())
    }

    /** HTTP clients tidy up the path before sending it, so write the request by hand. */
    private fun rawGet(path: String): String =
        Socket("localhost", port).use {
            it.getOutputStream()
                .write("GET $path HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n".toByteArray())
            it.getInputStream().readBytes().decodeToString()
        }

    /**
     * [JavabotApplication] also starts the bot's background jobs, which would disturb other tests.
     */
    private inner class TestApplication : Application<JavabotConfiguration>() {
        override fun initialize(bootstrap: Bootstrap<JavabotConfiguration>) {
            bootstrap.addBundle(ViewBundle())
        }

        override fun run(configuration: JavabotConfiguration, environment: Environment) {
            environment.jersey().register(injector.getInstance(AdminResource::class.java))
            environment.jersey().register(RuntimeExceptionMapper(configuration))
            environment
                .servlets()
                .addFilter(
                    "javadoc",
                    injector.getInstance(JavabotApplication.JavadocFilter::class.java),
                )
                .addMappingForUrlPatterns(
                    EnumSet.allOf(DispatcherType::class.java),
                    false,
                    "/javadoc/*",
                )
            environment.lifecycle().addServerLifecycleListener { server = it }
        }
    }
}
