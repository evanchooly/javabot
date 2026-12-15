package javabot.web

import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import javabot.Javabot

/** Starts the IRC bot once Quarkus is up. */
@ApplicationScoped
class JavabotApplication @Inject constructor(private val javabot: Javabot) {
    fun onStart(@Observes ev: StartupEvent) {
        javabot.start()
    }
}
