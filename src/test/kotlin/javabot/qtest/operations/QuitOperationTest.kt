package javabot.qtest.operations

import io.quarkus.test.junit.QuarkusTest
import javabot.BaseTest
import javabot.model.JavabotUser
import javabot.operations.QuitOperation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class QuitOperationTest : BaseTest() {
    @Test
    fun onlyAnAdminCanStopTheBot() {
        var exits = 0
        val operation =
            object : QuitOperation(bot, adminDao) {
                override fun exit() {
                    exits++
                }
            }
        val password = bot.configDao.get().password
        val visitor = JavabotUser("visitor", "visitor", "example.com")

        operation.handleMessage(message("~quit", user = visitor))
        operation.handleMessage(message("~quit $password", user = visitor))
        operation.handleMessage(message("~quit smoking"))
        assertEquals(0, exits)

        operation.handleMessage(message("~quit"))
        assertEquals(1, exits)

        // the next test gets its admin back from setup()
        adminDao.findAll().forEach { adminDao.delete(it) }
        operation.handleMessage(message("~quit", user = visitor))
        assertEquals(1, exits)
    }
}
