package javabot

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Produces
import javabot.dao.ConfigDao
import javax.net.ssl.SSLSocketFactory
import org.pircbotx.Configuration.Builder
import org.pircbotx.PircBotX
import org.pircbotx.cap.SASLCapHandler
import org.pircbotx.delay.StaticDelay

@ApplicationScoped
class IrcBotProducer {
    @Produces
    @ApplicationScoped
    fun ircBot(configDao: ConfigDao, ircAdapter: IrcAdapter): PircBotX {
        val config = configDao.get()
        val nick = config.nick
        val builder =
            Builder()
                .setName(nick)
                .setLogin(nick)
                .setAutoNickChange(false)
                .setAutoReconnect(true)
                // giving up would leave the process running with no connection
                .setAutoReconnectAttempts(Int.MAX_VALUE)
                .setAutoReconnectDelay(StaticDelay(30_000))
                .setCapEnabled(false)
                .addListener(ircAdapter)
                .addServer(config.server, config.port)
                .addCapHandler(SASLCapHandler(nick, config.password))
                .setSocketFactory(SSLSocketFactory.getDefault())
        return PircBotX(builder.buildConfiguration())
    }
}
