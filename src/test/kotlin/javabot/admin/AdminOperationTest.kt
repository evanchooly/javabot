package javabot.admin

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import javabot.BaseTest
import javabot.commands.AdminCommand
import javabot.commands.DisableOperation
import javabot.commands.EnableOperation
import javabot.commands.ListOperations
import javabot.operations.BotOperation
import javabot.operations.StandardOperation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder

@QuarkusTest
@TestMethodOrder(OrderAnnotation::class)
class AdminOperationTest : BaseTest() {

    companion object {
        private var disableOperationsSucceeded = false
    }

    @Inject private lateinit var listOperation: ListOperations
    @Inject private lateinit var disableOperation: DisableOperation
    @Inject private lateinit var enableOperation: EnableOperation

    @Test
    @Order(1)
    fun disableOperations() {
        val responses = listOperation.handleMessage(message("~admin listOperations"))
        try {
            for (name in responses[2].value.split(",")) {
                val opName = name.trim().split(" ")[0].trim()
                disableOperation.handleMessage(message("~admin disableOperation -name=${opName}"))

                val operation = findOperation(opName)
                assertTrue(
                    operation == null ||
                        operation is AdminCommand ||
                        operation is StandardOperation,
                    "${opName} should be disabled",
                )
            }
        } finally {
            enableAllOperations()
        }
        disableOperationsSucceeded = true
    }

    @Test
    @Order(2)
    fun enableOperations() {
        assumeTrue(disableOperationsSucceeded, "disableOperations must pass first")
        disableAllOperations()
        val allOperations = bot.getAllOperations()
        for ((key) in allOperations) {
            enableOperation.handleMessage(message("~admin enableOperation --name=${key}"))
        }
    }

    @Test
    fun enableUnknownOperation() {
        val responses =
            enableOperation.handleMessage(message("~admin enableOperation --name=NoSuchOperation"))
        assertEquals(1, responses.size)
        assertEquals(Sofia.adminOperationNotEnabled("NoSuchOperation"), responses[0].value)
    }

    private fun findOperation(name: String): BotOperation? {
        return bot.activeOperations.filter { op -> op.getName() == name }.firstOrNull()
    }

    @Test
    fun disableTakesTheSameOptionAsEnable() {
        try {
            for (option in listOf("--name", "-name")) {
                val enabled =
                    enableOperation.handleMessage(message("~admin enableOperation --name=Karma"))
                assertEquals(Sofia.adminOperationEnabled("Karma"), enabled[0].value)
                val disabled =
                    disableOperation.handleMessage(message("~admin disableOperation $option=Karma"))
                assertEquals(Sofia.adminOperationDisabled("Karma"), disabled[0].value)
            }
            // must not fall back to the name of the previous call
            enableOperation.handleMessage(message("~admin enableOperation"))
            assertNull(findOperation("Karma"))
        } finally {
            enableAllOperations()
        }
    }
}
