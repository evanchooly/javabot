package javabot.commands

import com.antwerkz.sofia.Sofia
import com.beust.jcommander.Parameter
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.Locale
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.ConfigDao

@Singleton
class Configure @Inject constructor(bot: Javabot, adminDao: AdminDao, var configDao: ConfigDao) :
    AdminCommand(bot, adminDao) {

    @Parameter(names = arrayOf("--property")) var property: String? = null
    @Parameter(names = arrayOf("--value")) var value: String? = null

    override fun parse(params: MutableList<String>) {
        // this is a singleton: forget the options of the previous call
        property = null
        value = null
        super.parse(params)
    }

    override fun execute(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val config = configDao.get()
        val property = property
        val value = value
        if (property == null || value == null) {
            responses.add(Message(event.user, config.toString()))
        } else {
            try {
                val name =
                    property.substring(0, 1).uppercase(Locale.getDefault()) + property.substring(1)
                val get = config.javaClass.getDeclaredMethod("get" + name)
                val type = get.returnType
                val set = config.javaClass.getDeclaredMethod("set" + name, type)
                try {
                    set.invoke(
                        config,
                        if (type == String::class.java) value.trim() else Integer.parseInt(value),
                    )
                    configDao.save(config)
                    responses.add(
                        Message(event.user, Sofia.configurationSetProperty(property, value))
                    )
                } catch (e: ReflectiveOperationException) {
                    responses.add(Message(event.user, e.message!!))
                } catch (e: IllegalArgumentException) {
                    responses.add(Message(event.user, e.message!!))
                }
            } catch (e: NoSuchMethodException) {
                responses.add(Message(event.user, Sofia.configurationUnknownProperty(property)))
            }
        }
        return responses
    }
}
