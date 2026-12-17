package javabot.commands

import com.antwerkz.sofia.Sofia
import com.beust.jcommander.Parameter
import com.beust.jcommander.ParameterException
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.model.Admin
import javabot.model.JavabotUser

@Singleton
class AddAdmin @Inject constructor(bot: Javabot, adminDao: AdminDao) : AdminCommand(bot, adminDao) {
    @Parameter(names = arrayOf("--name"), required = true) lateinit var userName: String
    @Parameter(names = arrayOf("--host"), required = true) lateinit var hostName: String

    override fun parse(params: MutableList<String>) {
        try {
            super.parse(params)
        } catch (e: ParameterException) {
            throw ParameterException(Sofia.adminAddUsage(), e)
        }
    }

    override fun execute(event: Message): List<Message> {
        val cloak = adminDao.cloak(hostName)
        val reply =
            if (userName.isBlank() || cloak == null) {
                Sofia.adminAddUsage()
            } else if (adminDao.getAdmin(JavabotUser(userName, "", cloak)) != null) {
                Sofia.adminAlready(userName)
            } else {
                // emails must be unique, so the cloak stands in for the one we don't know
                adminDao.save(Admin(userName, cloak, cloak, false))
                Sofia.adminAdded(userName)
            }
        return listOf(Message(event, reply))
    }
}
