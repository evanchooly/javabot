package javabot.qtest.model

import io.quarkus.test.junit.QuarkusTest
import javabot.BaseTest
import javabot.model.AdminEvent
import javabot.model.EventType
import javabot.model.State
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

@QuarkusTest
class AdminEventTest : BaseTest() {
    @Test
    fun aFailedEventDoesNotStopTheNextOne() {
        val failing =
            object : AdminEvent(BOT_EMAIL, EventType.ADD) {
                override fun add() = throw IllegalStateException("thrown by the test")
            }
        var seen: Any? = null
        val working =
            object : AdminEvent(BOT_EMAIL, EventType.DELETE) {
                override fun delete() {
                    seen = bot
                }
            }

        bot.submitEvent(failing)
        bot.submitEvent(working)
        waitForEvent(working, "the second event")

        assertEquals(State.FAILED, failing.state)
        assertEquals(State.COMPLETED, working.state)
        assertSame(bot, seen, "the fields of the event must be injected")
    }
}
