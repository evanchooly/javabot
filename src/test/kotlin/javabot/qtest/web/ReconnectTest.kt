package javabot.qtest.web

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.net.InetAddress
import java.net.ServerSocket
import javabot.BaseTest
import javabot.mocks.MockIrcAdapter
import javabot.web.JavabotHealthCheck
import javax.net.SocketFactory
import kotlin.concurrent.thread
import org.eclipse.microprofile.health.HealthCheckResponse
import org.eclipse.microprofile.health.Liveness
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.pircbotx.Configuration.Builder
import org.pircbotx.Configuration.ServerEntry
import org.pircbotx.PircBotX
import org.pircbotx.delay.StaticDelay

@QuarkusTest
class ReconnectTest : BaseTest() {
    @Inject @Liveness private lateinit var healthCheck: JavabotHealthCheck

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
        val adapter = bot.adapter as MockIrcAdapter
        assertTrue(healthCheck.call().status == HealthCheckResponse.Status.UP)
        adapter.disableOperation("isConnected")
        try {
            assertFalse(healthCheck.call().status == HealthCheckResponse.Status.UP)
        } finally {
            adapter.resetDisabledOperations()
        }
    }
}
