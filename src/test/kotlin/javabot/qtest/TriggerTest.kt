package javabot.qtest

import io.quarkus.test.junit.QuarkusTest
import javabot.BaseTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class TriggerTest : BaseTest() {
    @Test
    fun aNewTriggerAppliesAtOnce() {
        val config = bot.configDao.get()
        val original = config.trigger
        assertEquals(original, bot.startString)
        try {
            config.trigger = "!"
            bot.configDao.save(config)
            assertEquals("!", bot.startString)
        } finally {
            config.trigger = original
            bot.configDao.save(config)
        }
    }
}
