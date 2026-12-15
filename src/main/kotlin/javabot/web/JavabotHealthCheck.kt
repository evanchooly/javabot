package javabot.web

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import javabot.IrcAdapter
import org.eclipse.microprofile.health.HealthCheck
import org.eclipse.microprofile.health.HealthCheckResponse
import org.eclipse.microprofile.health.Liveness

@Liveness
@ApplicationScoped
class JavabotHealthCheck @Inject constructor(private val adapter: IrcAdapter) : HealthCheck {
    override fun call(): HealthCheckResponse {
        return if (adapter.isConnected()) HealthCheckResponse.up("javabot")
        else HealthCheckResponse.down("javabot: not connected to the IRC server")
    }
}
