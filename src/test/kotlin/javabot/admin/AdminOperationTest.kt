package javabot.admin

import com.antwerkz.sofia.Sofia
import javabot.BaseTest
import javabot.commands.AdminCommand
import javabot.commands.DisableOperation
import javabot.commands.EnableOperation
import javabot.commands.ListOperations
import javabot.operations.BotOperation
import javabot.operations.StandardOperation
import javax.inject.Inject
import org.testng.Assert
import org.testng.annotations.Test

class AdminOperationTest : BaseTest() {

    @Inject lateinit var listOperation: ListOperations
    @Inject lateinit var disableOperation: DisableOperation
    @Inject lateinit var enableOperation: EnableOperation

    @Test
    fun disableOperations() {
        val responses = listOperation.handleMessage(message("~admin listOperations"))
        try {
            for (name in responses[2].value.split(",")) {
                val opName = name.trim().split(" ")[0].trim()
                disableOperation.handleMessage(message("~admin disableOperation -name=${opName}"))

                val operation = findOperation(opName)
                Assert.assertTrue(
                    operation == null ||
                        operation is AdminCommand ||
                        operation is StandardOperation,
                    "${opName} should be disabled",
                )
            }
        } finally {
            enableAllOperations()
        }
    }

    @Test(dependsOnMethods = ["disableOperations"])
    fun enableOperations() {
        disableAllOperations()
        val allOperations = bot.get().getAllOperations()
        for ((key) in allOperations) {
            enableOperation.handleMessage(message("~admin enableOperation --name=${key}"))
        }
    }

    @Test
    fun enableUnknownOperation() {
        val responses =
            enableOperation.handleMessage(message("~admin enableOperation --name=NoSuchOperation"))
        Assert.assertEquals(responses.size, 1)
        Assert.assertEquals(responses[0].value, Sofia.adminOperationNotEnabled("NoSuchOperation"))
    }

    private fun findOperation(name: String): BotOperation? {
        return bot.get().activeOperations.filter { op -> op.getName() == name }.firstOrNull()
    }
}
