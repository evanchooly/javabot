package javabot.web

import com.sun.net.httpserver.HttpServer
import dev.morphia.query.filters.Filters.eq
import io.quarkus.test.common.QuarkusTestResource
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager
import io.quarkus.test.common.http.TestHTTPResource
import io.quarkus.test.junit.QuarkusTest
import io.smallrye.jwt.build.Jwt
import java.net.CookieManager
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javabot.BaseTest
import javabot.model.Admin
import javabot.model.Factoid
import org.bson.types.ObjectId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Walks through the real login redirects, with [FakeProvider] standing in for Google. */
@QuarkusTest
@QuarkusTestResource(FakeProvider::class, restrictToAnnotatedClass = true)
class LoginTest : BaseTest() {
    @TestHTTPResource("/") lateinit var baseUri: URI

    @Test
    fun adminCanLogIn() {
        val client = login(BOT_EMAIL)
        for (path in listOf("/admin", "/admin/config", "/admin/javadoc", "/admin/newChannel")) {
            val response = client.request("GET", path)
            assertEquals(200, response.statusCode(), path)
            assertTrue(response.body().contains("<form"), "$path: ${response.body()}")
        }
        assertTrue(client.request("GET", "/").body().contains("/admin/config"), "admin menu")

        val victim = Admin("victim", "victim@example.com", "host", false)
        adminDao.save(victim)
        client.request("GET", "/admin/delete/${victim.id}")
        assertNotNull(adminDao.find(victim.id!!), "a link must not delete anything")
        assertEquals(200, client.request("POST", "/admin/delete/${victim.id}").statusCode())
        assertNull(adminDao.find(victim.id!!))
    }

    @Test
    fun onlyTheFirstAdminIsAnOwner() {
        val client = login(BOT_EMAIL)
        val emails = listOf("added@example.com", "moved@example.com")
        try {
            assertEquals(200, client.saveAdmin("added", emails[0]).statusCode())
            val added = adminDao.getAdminByEmailAddress(emails[0])!!
            assertFalse(added.botOwner)

            val other = login(emails[0])
            assertEquals(403, other.saveAdmin("x", emails[1], owner().id).statusCode())
            assertEquals(403, other.saveAdmin("x", BOT_EMAIL).statusCode())
            assertEquals(400, client.saveAdmin("x", emails[1], owner().id).statusCode())
            assertEquals(TEST_USER.nick, owner().ircName)

            added.botOwner = true
            adminDao.save(added)
            client.saveAdmin("renamed", emails[0])
            assertEquals("renamed", adminDao.find(added.id)!!.ircName)
            assertTrue(adminDao.find(added.id)!!.botOwner, "an edit must keep the owner")

            val form = client.request("GET", "/admin/edit/${added.id}").body()
            assertTrue(form.contains("""name="id" value="${added.id}""""), form)
            assertEquals(409, client.saveAdmin("x", BOT_EMAIL, added.id).statusCode())
            assertEquals(emails[0], adminDao.find(added.id)!!.emailAddress)
            client.saveAdmin("renamed", emails[1], added.id)
            assertNull(adminDao.getAdminByEmailAddress(emails[0]), "an edit must not add an admin")
            assertEquals(emails[1], adminDao.find(added.id)!!.emailAddress)
            assertTrue(adminDao.find(added.id)!!.botOwner, "a new email must keep the owner")
        } finally {
            emails.forEach { adminDao.delete(adminDao.getAdminByEmailAddress(it)) }
        }
    }

    @Test
    fun onlyAdminsCanToggleAFactoidLock() {
        val factoid = Factoid("lock icon", "value", "someone")
        datastore.save(factoid)
        val path = "/admin/toggleLock/${factoid.id}"
        fun locked() =
            datastore.find(Factoid::class.java).filter(eq("_id", factoid.id)).first()!!.locked
        try {
            val admin = login(BOT_EMAIL)
            assertEquals(405, admin.request("GET", path).statusCode())
            assertEquals(403, login("visitor@example.com").request("POST", path).statusCode())
            assertEquals(302, newClient().request("POST", path).statusCode())
            assertFalse(locked())

            for (expected in listOf(true, false)) {
                val response = admin.request("POST", path)
                assertEquals(200, response.statusCode())
                assertEquals("$expected", response.body())
                assertEquals(expected, locked())
            }

            for (id in listOf("nonsense", ObjectId().toString())) {
                assertEquals(404, admin.request("POST", "/admin/toggleLock/$id").statusCode(), id)
            }
            val link = """<a id="${factoid.id}""""
            assertTrue(admin.request("GET", "/factoids?name=lock%20icon").body().contains(link))
        } finally {
            datastore.delete(factoid)
        }
    }

    @Test
    fun apisNeedANameAndAVersion() {
        val client = login(BOT_EMAIL)
        val count = apiDao.findAll().size
        for (form in
            listOf(
                "name=&groupId=&artifactId=&version=",
                "name=bad&groupId=&artifactId=&version=",
                "name=&groupId=g&artifactId=&version=1",
                "name=..&groupId=g&artifactId=a&version=1",
                "name=bad&groupId=g&artifactId=a&version=../..",
            )) {
            assertEquals(400, client.postForm("/admin/addApi", form).statusCode(), form)
        }
        assertEquals(count, apiDao.findAll().size)
    }

    @Test
    fun othersAreKeptOut() {
        adminDao.getAdminByEmailAddress(UNVERIFIED)
            ?: adminDao.save(Admin("unverified", UNVERIFIED, "host", false))
        for (email in listOf("visitor@example.com", UNVERIFIED)) {
            val client = login(email)
            assertEquals(403, client.request("GET", "/admin/config").statusCode(), email)
            assertEquals(403, client.request("POST", "/admin/enableOperation/Karma").statusCode())
            assertFalse(client.request("GET", "/").body().contains("/admin/config"), email)
        }
        assertEquals(302, newClient().request("GET", "/admin/config").statusCode())
    }

    private fun newClient(): HttpClient =
        HttpClient.newBuilder().cookieHandler(CookieManager()).build()

    private fun login(email: String): HttpClient {
        val client = newClient()
        val toProvider = client.request("GET", "/admin")
        assertEquals(302, toProvider.statusCode())
        val query =
            URI(toProvider.headers().firstValue("Location").get()).rawQuery.split("&").associate {
                it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), Charsets.UTF_8)
            }
        assertTrue(query["scope"]!!.split(" ").contains("email"), "$query")
        // FakeProvider uses the code as the email of the person who logs in
        val back = client.request("GET", "/admin?code=$email&state=${query["state"]}")
        assertTrue(back.statusCode() in listOf(200, 302, 403), "${back.statusCode()}")
        return client
    }

    private fun owner() = adminDao.getAdminByEmailAddress(BOT_EMAIL)!!

    private fun HttpClient.saveAdmin(ircName: String, email: String, id: ObjectId? = null) =
        postForm("/admin/add", "id=${id ?: ""}&ircName=$ircName&hostName=host&emailAddress=$email")

    private fun HttpClient.postForm(path: String, form: String): HttpResponse<String> =
        send(
            HttpRequest.newBuilder(baseUri.resolve(path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(BodyPublishers.ofString(form))
                .build(),
            BodyHandlers.ofString(),
        )

    private fun HttpClient.request(method: String, path: String): HttpResponse<String> =
        send(
            HttpRequest.newBuilder(baseUri.resolve(path))
                .method(method, BodyPublishers.noBody())
                .build(),
            BodyHandlers.ofString(),
        )
}

const val UNVERIFIED = "unverified@example.com"

class FakeProvider : QuarkusTestResourceLifecycleManager {
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
    private val url = "http://localhost:${server.address.port}"

    override fun start(): Map<String, String> {
        val public = keys.public as RSAPublicKey
        val base64 = Base64.getUrlEncoder().withoutPadding()
        val modulus =
            base64.encodeToString(
                public.modulus.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
            )
        val exponent = base64.encodeToString(public.publicExponent.toByteArray())
        json("/.well-known/openid-configuration") {
            """{"issuer":"$url","authorization_endpoint":"$url/auth","token_endpoint":"$url/token",
                "jwks_uri":"$url/keys"}"""
        }
        json("/keys") {
            """{"keys":[{"kty":"RSA","kid":"k","alg":"RS256","use":"sig","n":"$modulus","e":"$exponent"}]}"""
        }
        json("/token") { body ->
            val email =
                body
                    .split("&")
                    .first { it.startsWith("code=") }
                    .substringAfter("=")
                    .let { URLDecoder.decode(it, Charsets.UTF_8) }
            val idToken =
                Jwt.issuer(url)
                    .subject(email)
                    .audience("client")
                    .claim("email", email)
                    .claim("email_verified", email != UNVERIFIED)
                    .expiresIn(300)
                    .jws()
                    .keyId("k")
                    .sign(keys.private)
            // like Google, the access token is not a JWT
            """{"access_token":"opaque","token_type":"Bearer","expires_in":300,"id_token":"$idToken"}"""
        }
        server.start()
        return mapOf(
                "quarkus.oidc.tenant-enabled" to "true",
                "quarkus.oidc.auth-server-url" to url,
                "quarkus.oidc.client-id" to "client",
                "quarkus.oidc.credentials.secret" to "a-secret-that-is-long-enough-for-a-test",
            )
            .flatMap { (key, value) -> listOf(key to value, "%test.$key" to value) }
            .toMap()
    }

    private fun json(path: String, answer: (String) -> String) {
        server.createContext(path) { exchange ->
            val bytes = answer(exchange.requestBody.readBytes().decodeToString()).toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    override fun stop() = server.stop(0)
}
