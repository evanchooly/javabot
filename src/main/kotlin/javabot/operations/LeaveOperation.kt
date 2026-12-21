package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.Locale
import javabot.Javabot
import javabot.Message
import javabot.NoOperationMessage
import javabot.dao.AdminDao

@Singleton
class LeaveOperation @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    BotOperation(bot, adminDao) {

    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val message = event.value
        val channel = event.channel
        val sender = event.user
        if ("leave" == message.lowercase(Locale.getDefault())) {
            if (channel == null) {
                responses.add(Message(event, Sofia.leavePrivmsg(sender.nick)))
            } else if (!isAdminUser(sender)) {
                responses.add(Message(event, Sofia.notAdmin(sender.nick)))
            } else {
                // sent directly: a response would only go out after the bot has left
                bot.message(channel.name, Sofia.leaveChannel(sender.nick))
                bot.leaveForAWhile(channel, sender)
                responses.add(NoOperationMessage(event, "left ${channel.name}"))
            }
        }
        return responses
    }
}
