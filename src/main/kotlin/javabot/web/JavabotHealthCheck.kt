package javabot.web

import com.codahale.metrics.health.HealthCheck
import javabot.IrcAdapter

class JavabotHealthCheck(private val adapter: IrcAdapter) : HealthCheck() {
    @Throws(Exception::class)
    override fun check(): Result {
        return if (adapter.isConnected()) Result.healthy()
        else Result.unhealthy("Not connected to the IRC server")
    }
}
