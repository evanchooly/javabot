package javabot.operations

import com.antwerkz.sofia.Sofia
import dev.morphia.Datastore
import dev.morphia.query.FindOptions
import dev.morphia.query.Sort
import dev.morphia.query.filters.Filters.eq
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.format.DateTimeFormatter.ofPattern
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.model.Logs

@Singleton
class LogsOperation @Inject constructor(bot: Javabot, adminDao: AdminDao, var ds: Datastore) :
    BotOperation(bot, adminDao) {

    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val command = event.value.substringBefore(" ")
        // there is no channel to show in a private message
        if (event.channel != null && command.equals(KEYWORD_LOGS, ignoreCase = true)) {
            val nickname = event.value.substring(command.length).trim()
            val options = FindOptions().sort(Sort.descending("updated")).limit(LIMIT)
            val query = ds.find(Logs::class.java, options)
            query.filter(eq("channel", event.channel.name))
            if (nickname.isNotEmpty()) {
                query.filter(eq("nick", nickname))
            }
            query.toList().asReversed().forEach {
                responses.add(
                    // privately: this many lines would flood the channel
                    Message(
                        event.user,
                        Sofia.logsEntry(
                            it.updated.format(ofPattern("HH:mm")),
                            it.nick!!,
                            it.message,
                        ),
                    )
                )
            }
            if (responses.isEmpty()) {
                responses.add(
                    Message(
                        event,
                        if (nickname.isEmpty()) Sofia.logsNone()
                        else Sofia.logsNoneForNick(nickname),
                    )
                )
            }
        }
        return responses
    }

    companion object {
        private const val KEYWORD_LOGS = "logs"
        private const val LIMIT = 20
    }
}
