package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.Locale
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.ChangeDao
import javabot.dao.ChannelDao
import javabot.dao.FactoidDao
import javabot.model.Factoid
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@Singleton
class AddFactoidOperation
@Inject
constructor(
    bot: Javabot,
    adminDao: AdminDao,
    var factoidDao: FactoidDao,
    var changeDao: ChangeDao,
    var channelDao: ChannelDao,
) : BotOperation(bot, adminDao), StandardOperation {

    companion object {
        val log: Logger = LoggerFactory.getLogger(AddFactoidOperation::class.java)
    }

    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        var message = event.value
        val channel = event.channel
        val admin = isAdminUser(event.user)
        val index = message.indexOf(" is ")
        if (index != -1) {
            if ((channel == null || !channel.name.startsWith("#")) && !admin) {
                responses.add(Message(event, Sofia.privmsgChange()))
            } else {
                var key = message.substring(0, index)
                message = message.substring(index + 4).trim()
                var factoid: Factoid? = null

                val redefine = key.startsWith("no ", true) || key.startsWith("no, ", true)
                var exists = false
                if (redefine) {
                    key = key.substring(key.indexOf(" "))
                }
                // everything below must use the name the factoid is saved under: looking up "foo?"
                // would miss a locked "foo"
                key =
                    key.trim()
                        .removePrefix(",")
                        .lowercase(Locale.getDefault())
                        .dropLastWhile { it in ".?! " }
                        .trim()
                if (redefine) {
                    factoid = factoidDao.getFactoid(key)
                    if (factoid == null) {
                        responses.add(Message(event.channel, event.user, Sofia.factoidUnknown(key)))
                    } else {
                        exists = true
                    }
                } else {
                    if (key.isEmpty()) {
                        responses.add(Message(event, Sofia.factoidInvalidName()))
                    } else if (message.isEmpty()) {
                        responses.add(Message(event, Sofia.factoidInvalidValue()))
                    } else {
                        // shortcut: check-then-save, so two adds of one name at the same moment
                        // both save; if duplicates show up, merge them and make the upperName
                        // index unique
                        factoid = factoidDao.getFactoid(key)
                        if (factoid != null) {
                            responses.add(
                                Message(event, Sofia.factoidExists(factoid.name, event.user.nick))
                            )
                            exists = true
                        } else {
                            factoid = Factoid(key, userName = event.user.nick)
                        }
                    }
                }
                if (factoid != null) {
                    val value =
                        if (message.startsWith("<see>")) message.lowercase(Locale.getDefault())
                        else message
                    val old =
                        if (redefine) factoidDao.redefine(factoid.id, value, event.user.nick, admin)
                        else null
                    val locked = if (redefine) old == null else factoid.locked && !admin
                    if (redefine && old == null && !factoidDao.hasFactoid(key)) {
                        responses.add(Message(event, Sofia.factoidUnknown(key)))
                    } else if (locked) {
                        changeDao.logChangingLockedFactoid(
                            event.user.nick,
                            key,
                            channel?.name ?: "private message",
                        )
                        responses.add(Message(event, Sofia.factoidLocked(event.user.nick)))
                    } else if (!exists || redefine) {
                        if (old != null) {
                            changeDao.logFactoidChanged(
                                event.user.nick,
                                factoid.name,
                                old.value,
                                message,
                                channelDao.location(channel),
                            )
                        } else {
                            factoid.value = value
                            factoidDao.save(factoid)
                            changeDao.logFactoidAdded(
                                event.user.nick,
                                factoid.name,
                                factoid.value,
                                channelDao.location(channel),
                            )
                        }
                        responses.add(Message(event, Sofia.ok(event.user.nick)))
                    }
                }
            }
        }
        return responses
    }

    /**
     * Adding factoids should happen after everything else has had a chance to run. See issue #88.
     */
    override fun getPriority(): Int {
        return 1
    }
}
