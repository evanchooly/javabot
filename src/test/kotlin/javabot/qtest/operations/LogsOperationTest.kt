package javabot.qtest.operations

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.time.LocalDateTime
import java.util.UUID
import javabot.BaseTest
import javabot.model.Logs
import javabot.model.Logs.Type
import javabot.operations.LogsOperation
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@QuarkusTest
class LogsOperationTest : BaseTest() {
    @Inject private lateinit var operation: LogsOperation

    @BeforeEach
    @AfterEach
    fun clearLogs() {
        logsDao.deleteAllForChannel(TEST_CHANNEL.name)
    }

    @Test
    fun TEST_CHANNELLogs() {
        datastore.find(Logs::class.java).delete()
        // Add a known and unique message to the logs so we can validate that we are testing against
        // new data
        val uuid = UUID.randomUUID().toString()
        logsDao.logMessage(Type.MESSAGE, TEST_CHANNEL, TEST_USER, uuid)
        val list = operation.handleMessage(message("~logs"))
        assertFalse(list.isEmpty())
        assertTrue(list[0].value.contains(uuid))
    }

    @Test
    fun testNickSpecificLogsWhenNoLogsForNick() {
        // We generate unique user names so that existing data in the DB doesn't interfere with this
        // unit test
        val uuid = UUID.randomUUID().toString()
        val list = operation.handleMessage(message("~logs ${uuid}"))
        assertEquals(1, list.size)
        assertTrue(list[0].value.contains("No logs found for nick: $uuid"))
    }

    @Test
    fun testNickSpecificLogsWhenLogs() {
        val uuid = UUID.randomUUID().toString()
        val list = operation.handleMessage(message("~logs ${uuid}"))
        val listSize = list.size
        assertEquals(1, listSize)
        assertTrue(list[0].value.contains(uuid))
    }

    @Test
    fun limitsToNewestLogsOldestFirst() {
        val start = LocalDateTime.now().minusHours(1)
        datastore.save(
            (1..201).map {
                Logs(
                    TEST_USER.nick,
                    "entry $it.",
                    Type.MESSAGE,
                    TEST_CHANNEL.name,
                    start.plusSeconds(it.toLong()),
                )
            }
        )

        val all = operation.handleMessage(message("~logs"))
        assertEquals(20, all.size)
        assertTrue(all.all { it.channel == null && it.user == TEST_USER }, "must be private")
        assertTrue(all.first().value.endsWith("entry 182."))
        assertTrue(all.last().value.endsWith("entry 201."))

        val forNick = operation.handleMessage(message("~logs ${TEST_USER.nick}"))
        assertEquals(20, forNick.size)
        assertTrue(forNick.first().value.endsWith("entry 182."))
        assertTrue(forNick.last().value.endsWith("entry 201."))
    }

    @Test
    fun leavesOtherMessagesAlone() {
        logsDao.logMessage(Type.MESSAGE, TEST_CHANNEL, TEST_USER, "something")
        assertEquals(0, operation.handleMessage(message("~logstash")).size)
        assertEquals(0, operation.handleMessage(privateMessage("logs")).size)
        assertEquals(1, operation.handleMessage(message("~LOGS")).size)
    }
}
