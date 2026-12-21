package javabot.commands

import com.antwerkz.sofia.Sofia
import com.beust.jcommander.Parameter
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.FactoidDao

@Singleton
class UnlockFactoid
@Inject
constructor(bot: Javabot, adminDao: AdminDao, var factoidDao: FactoidDao) :
    AdminCommand(bot, adminDao) {

    // required: without a name, the singleton would still have the one of the previous call
    @Parameter(required = true) lateinit var args: MutableList<String>

    /*
        override
        protected fun parse(params: MutableList<String>) {
            val cli = message.substring(params[0].length()).trim()
            JCommander(this).parse(cli)
        }
    */

    override fun execute(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val factoidName = args.joinToString(" ")
        val factoid = factoidDao.getFactoid(factoidName)
        if (factoid == null) {
            responses.add(Message(event, Sofia.factoidUnknown(factoidName)))
        } else {
            factoidDao.setLocked(factoid.id, false)
            responses.add(Message(event, "${factoidName} unlocked."))
        }

        return responses
    }
}
