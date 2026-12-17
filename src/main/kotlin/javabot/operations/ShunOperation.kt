package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.ShunDao

/**
 * Causes the bot to disregard bot triggers for a few minutes. Useful to de-fang abusive users
 * without ejecting the bot from a channel entirely.
 */
@Singleton
class ShunOperation @Inject constructor(bot: Javabot, adminDao: AdminDao, var shunDao: ShunDao) :
    BotOperation(bot, adminDao) {
    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val message = event.value
        if (message == "shun" || message.startsWith("shun ")) {
            if (isAdminUser(event.user)) {
                responses.add(Message(event, shun(message.substring(4).trim().split(" "))))
            } else {
                responses.add(Message(event, Sofia.notAdmin(event.user.nick)))
            }
        }
        return responses
    }

    private fun shun(parts: List<String>): String {
        val victim = parts[0]
        val seconds = if (parts.size == 1) 5 * 60 else parts[1].toIntOrNull() ?: 0
        if (victim.isEmpty() || seconds <= 0) {
            return Sofia.shunUsage()
        }
        if (shunDao.isShunned(victim)) {
            return Sofia.alreadyShunned(victim)
        }
        val until = LocalDateTime.now().plusSeconds(seconds.toLong())
        shunDao.addShun(victim, until)

        return Sofia.shunned(victim, Date.from(until.atZone(ZoneId.systemDefault()).toInstant()))
    }
}
