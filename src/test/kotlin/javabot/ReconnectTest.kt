package javabot

import java.net.InetAddress
import java.net.ServerSocket
import javabot.mocks.MockIrcAdapter
import javabot.web.JavabotHealthCheck
import javax.net.SocketFactory
import kotlin.concurrent.thread
import org.pircbotx.Configuration.Builder
import org.pircbotx.Configuration.ServerEntry
import org.pircbotx.PircBotX
import org.pircbotx.delay.StaticDelay
import org.testng.Assert.assertFalse
import org.testng.Assert.assertTrue
import org.testng.annotations.Test

class ReconnectTest : BaseTest() {
    @Test
    fun reconnectsAfterDroppedConnection() {
        val configured = ircBot.get().configuration
        assertTrue(configured.autoReconnectDelay.delay > 0, "should pause between attempts")

        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 10_000
            val irc =
                PircBotX(
                    Builder(configured)
                        .setServers(listOf(ServerEntry("localhost", server.localPort)))
                        .setSocketFactory(SocketFactory.getDefault())
                        .setAutoReconnectDelay(StaticDelay(10))
                        .buildConfiguration()
                )
            thread(isDaemon = true) { irc.startBot() }
            try {
                // more drops than PircBotX's default limit of 5 attempts
                repeat(7) { server.accept().close() }
            } finally {
                irc.stopBotReconnect()
            }
        }
    }

    @Test
    fun healthCheckReportsConnection() {
        val adapter = bot.get().adapter as MockIrcAdapter
        val check = JavabotHealthCheck(adapter)
        assertTrue(check.execute().isHealthy)
        adapter.disableOperation("isConnected")
        try {
            assertFalse(check.execute().isHealthy)
        } finally {
            adapter.resetDisabledOperations()
        }
    }
}
