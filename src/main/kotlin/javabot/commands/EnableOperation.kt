package javabot.commands

import com.antwerkz.sofia.Sofia
import com.beust.jcommander.Parameter
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao

@Singleton
class EnableOperation @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    OperationsCommand(bot, adminDao) {
    @Parameter(
        names = arrayOf("--name"),
        description = "The name of the operation to enable",
        required = true,
    )
    lateinit var operationName: String

    override fun execute(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        if (bot.enableOperation(operationName)) {
            responses.add(Message(event, Sofia.adminOperationEnabled(operationName)))
            listCurrent(event, responses)
        } else {
            responses.add(Message(event, Sofia.adminOperationNotEnabled(operationName)))
        }

        return responses
    }
}
