package javabot.commands

import com.antwerkz.sofia.Sofia
import com.beust.jcommander.Parameter
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.ChannelDao

@Singleton
class AddChannel @Inject constructor(bot: Javabot, adminDao: AdminDao, var channelDao: ChannelDao) :
    AdminCommand(bot, adminDao) {
    @Parameter(names = arrayOf("--name"), required = true) lateinit var channelName: String
    @Parameter(names = arrayOf("--logged"), arity = 1) var logged = true
    @Parameter(names = arrayOf("--password")) var password: String = ""

    override fun parse(params: MutableList<String>) {
        // this is a singleton: forget the options of the previous call
        logged = true
        password = ""
        super.parse(params)
    }

    override fun execute(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        if (channelName.startsWith("#")) {
            var channel = channelDao.get(channelName)
            val isLogged = java.lang.Boolean.valueOf(logged)
            if (channel == null) {
                channel = channelDao.create(channelName, isLogged, password)
            } else {
                channel.logged = isLogged
                channelDao.save(channel)
            }

            responses.add(
                Message(
                    event,
                    if (isLogged) Sofia.adminJoiningLoggedChannel(channelName)
                    else Sofia.adminJoiningChannel(channelName),
                )
            )
            bot.joinChannel(channel)
            // sent directly, right after the JOIN: a response needs a channel that the server has
            // already confirmed
            bot.message(channel.name, Sofia.adminJoinedChannel(event.user.nick))
        } else {
            responses.add(Message(event, Sofia.adminBadChannelName()))
        }

        return responses
    }
}
