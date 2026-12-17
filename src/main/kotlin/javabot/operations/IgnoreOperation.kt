package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao

@Singleton
class IgnoreOperation @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    BotOperation(bot, adminDao) {
    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val message = event.value
        if (message.startsWith("ignore ")) {
            if (isAdminUser(event.user)) {
                val parts = message.split(" ")
                bot.addIgnore(parts[1])
                responses.add(Message(event, Sofia.botIgnoring(parts[1])))
            } else {
                responses.add(Message(event, Sofia.notAdmin(event.user.nick)))
            }
        }
        return responses
    }
}
