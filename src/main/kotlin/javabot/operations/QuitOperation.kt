package javabot.operations

import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao

@Singleton
open class QuitOperation @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    BotOperation(bot, adminDao) {

    override fun handleMessage(event: Message): List<Message> {
        // not isAdminUser(): that is true for everybody while there are no admins yet
        if (
            event.value.trim().equals("quit", ignoreCase = true) &&
                adminDao.getAdmin(event.user) != null
        ) {
            exit()
        }
        return listOf()
    }

    protected open fun exit() {
        System.exit(0)
    }
}
