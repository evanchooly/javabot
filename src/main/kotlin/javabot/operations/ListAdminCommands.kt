package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.commands.AdminCommand
import javabot.dao.AdminDao

@Singleton
class ListAdminCommands @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    AdminCommand(bot, adminDao) {
    override fun execute(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val list =
            bot.getAllOperations().values.filterIsInstance<AdminCommand>().map {
                it.getCommandName()
            }
        responses.add(
            Message(event, Sofia.adminKnownCommands(event.user.nick, list.joinToString(", ")))
        )
        return responses
    }
}
