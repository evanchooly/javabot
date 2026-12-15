package javabot.admin

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.io.File
import javabot.BaseTest
import javabot.JavabotConfig
import javabot.dao.JavadocClassDao
import javabot.model.ApiEvent
import javabot.model.javadoc.JavadocApi
import javabot.operations.JavadocOperation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder

@QuarkusTest
@TestMethodOrder(OrderAnnotation::class)
class JavadocTest : BaseTest() {
    companion object {
        val eeVersion = "8.0.0"
        val eeApiName = "JakartaEE8"
        private var coreSucceeded = false
        private var jakartaEESucceeded = false
    }

    @Inject private lateinit var classDao: JavadocClassDao

    @Inject private lateinit var config: JavabotConfig

    @Inject private lateinit var operation: JavadocOperation

    @BeforeAll
    fun drops() {
        apiDao.delete(eeApiName)
    }

    private fun checkServlets(api: JavadocApi) {
        assertNotNull(
            classDao.getClass(api, "javax.servlet.http", "HttpServletRequest"),
            "Should find an entry for ${api.name}/javax.servlet.http.HttpServletRequest",
        )

        scanForResponse(
            operation.handleMessage(message("~javadoc HttpServlet")),
            "javax/servlet/http/HttpServlet.html",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc HttpServlet.doGet(*)")),
            "javax/servlet/http/HttpServlet.html#doGet",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc HttpServletRequest")),
            "javax/servlet/http/HttpServletRequest.html",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc HttpServletRequest.getMethod()")),
            "javax/servlet/http/HttpServletRequest.html#getMethod",
        )
        checkServletFile()
    }

    private fun checkServletFile() {
        val uri = File("javadoc/$eeApiName/$eeVersion/javax/servlet/http/HttpServlet.html")
        assertTrue(uri.exists())
    }

    private fun verifyMapCount() {
        val list = classDao.getClass(null, "Map")
        assertEquals(1, list.size, "Should have found only 1:  $list")
    }

    @Test
    @Order(1)
    fun core() {
        val api = loadApi("JDK", version = "11")
        assertEquals(1, classDao.getClass(api, "Map").size)
        assertNotNull(
            classDao.getClass(api, "java.lang", "Integer"),
            "Should find an entry for ${api.name}'s java.lang.Integer",
        )
        assertNotNull(
            classDao.getClass(api, "java.util", "List"),
            "Should find an entry for ${api.name}'s java.util.List",
        )
        assertNotNull(
            classDao.getClass(api, "java.sql", "ResultSet"),
            "Should find an entry for ${api.name}'s java.sql.ResultSet",
        )
        assertNotNull(
            classDao.getClass(api, "java.util.Map.Entry"),
            "Should find an entry for ${api.name}'s java.util.Map.Entry",
        )
        assertNotNull(
            classDao.getClass(api, "Map.Entry"),
            "Should find an entry for ${api.name}'s java.util.Map.Entry",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc Map.Entry")),
            "${api.baseUrl}/java.base/java/util/Map.Entry.html",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc String.chars()")),
            "${api.baseUrl}/java.base/java/lang/String.html#chars()",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc ResultSet.getInt(*)")),
            "${api.baseUrl}/java.sql/java/sql/ResultSet.html#getInt",
        )
        coreSucceeded = true
    }

    @Test
    @Order(2)
    fun jakartaEE() {
        assumeTrue(coreSucceeded, "core must pass first")
        val api = loadApi(eeApiName, "jakarta.platform", "jakarta.jakartaee-api", "8.0.0")
        verifyMapCount()
        scanForResponse(
            operation.handleMessage(message("~javadoc Annotated")),
            "javax/enterprise/inject/spi/Annotated.html",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc Annotated.getAnnotation(*)")),
            "javax/enterprise/inject/spi/Annotated.html#getAnnotation",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc ContextService")),
            "javax/enterprise/concurrent/ContextService.html",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc ContextService.createContextualProxy(*)")),
            "createContextualProxy-java.lang.Object-java.lang.Class...-",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc ContextService.createContextualProxy(*)")),
            "createContextualProxy-java.lang.Object-java.util.Map-java.lang.Class...-",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc ContextService.createContextualProxy(*)")),
            "createContextualProxy-T-java.lang.Class-",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc ContextService.createContextualProxy(*)")),
            "createContextualProxy-T-java.util.Map-java.lang.Class-",
        )
        checkServlets(api)
        jakartaEESucceeded = true
    }

    @Test
    @Order(3)
    fun guava() {
        assumeTrue(coreSucceeded && jakartaEESucceeded, "core and jakartaEE must pass first")
        val apiName = "guava"
        val guava = loadApi(apiName, "com.google.guava", "guava", "28.2-jre")
        val classCount = classDao.count()

        assertEquals(1, classDao.getClass(guava, "ArrayTable").size)
        assertEquals(1, classDao.getClass(guava, "AbstractCache").size)
        assertEquals(1, classDao.getClass(guava, "ArrayBasedCharEscaper").size)
        assertEquals(1, classDao.getClass(null, "ArrayList").size)
        assertEquals(1, classDao.getClass(null, "HttpServlet").size)

        classDao.delete(classDao.getClass(guava, "AbstractCache")[0])
        classDao.delete(classDao.getClass(guava, "ArrayTable")[0])

        assertEquals(classCount - 2, classDao.count())

        assertEquals(1, classDao.getClass(null, "ArrayList").size)
        assertEquals(1, classDao.getClass(null, "HttpServlet").size)

        assertEquals(0, classDao.getClass(guava, "AbstractCache").size)
        assertEquals(0, classDao.getClass(guava, "ArrayTable").size)

        val event = ApiEvent.reload(TEST_USER.nick, apiName)
        eventInjector.inject(event)
        event.handle()

        assertEquals(1, classDao.getClass(event.api, "AbstractCache").size)
        assertEquals(1, classDao.getClass(event.api, "ArrayTable").size)
        assertEquals(1, classDao.getClass(null, "ArrayList").size)
        assertEquals(1, classDao.getClass(null, "HttpServlet").size)
    }

    /** Its classes are a module, but its javadoc was built by Java 8 and has no module folder. */
    @Test
    @Order(100)
    fun moduleWithPlainJavadoc() {
        val api = loadApi("JacksonTest", "com.fasterxml.jackson.core", "jackson-databind", "2.16.0")
        val mapper = classDao.getClass(api, "com.fasterxml.jackson.databind", "ObjectMapper")
        val page = mapper!!.url.substringAfter("/javadoc/")
        assertTrue(File("javadoc/$page").exists(), page)
    }
}
