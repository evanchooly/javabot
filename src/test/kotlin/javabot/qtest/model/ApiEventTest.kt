package javabot.qtest.model

import io.quarkus.test.junit.QuarkusTest
import java.io.File
import java.util.UUID
import javabot.BaseTest
import javabot.model.ApiEvent
import javabot.model.javadoc.JavadocApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@QuarkusTest
class ApiEventTest : BaseTest() {
    private val other = File("javadoc/api-event-test-${UUID.randomUUID()}")

    @ParameterizedTest
    @CsvSource("'', ''", "'', 1", "OTHER, ''", "., 1", "OTHER/.., 1/..")
    fun badNamesDeleteNothing(name: String, version: String) {
        val api = JavadocApi()
        api.name = name.replace("OTHER", other.name)
        api.version = version
        assertEquals(true, survives(api))
    }

    @Test
    fun deletesTheFolderOfTheApi() {
        val api = JavadocApi()
        api.name = other.name
        api.version = "1"
        assertEquals(false, survives(api))
    }

    /** Deletes the API and tells whether the page in "1" of the other API is still there. */
    private fun survives(api: JavadocApi): Boolean {
        val page = File(other, "1/index.html")
        page.parentFile.mkdirs()
        page.writeText("docs")
        try {
            val event = ApiEvent.drop(BOT_EMAIL, api)
            eventInjector.inject(event)
            event.handle()
            return page.exists()
        } finally {
            other.deleteRecursively()
        }
    }
}
