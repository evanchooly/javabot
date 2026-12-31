package javabot.commands

import com.antwerkz.sofia.Sofia
import com.beust.jcommander.Parameter
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.NickServDao
import javabot.model.NickServInfo

@Singleton
class NickServLookup
@Inject
constructor(bot: Javabot, adminDao: AdminDao, var nickServDao: NickServDao) :
    AdminCommand(bot, adminDao) {

    @Parameter(required = true) lateinit var nick: String

    override fun execute(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val info = validateNickServAccount()
        if (info == null) {
            responses.add(Message(event.user, Sofia.nickservNotResponding()))
        } else {
            info.toNickServFormat().forEach { line -> responses.add(Message(event.user, line)) }
        }

        return responses
    }

    /** @return null if NickServ did not answer within 30 seconds */
    private fun validateNickServAccount(): NickServInfo? {
        nickServDao.find(nick)?.let {
            return it
        }
        bot.message("NickServ", "info $nick")
        repeat(300) {
            Thread.sleep(100)
            nickServDao.find(nick)?.let {
                return it
            }
        }
        return null
    }
}
