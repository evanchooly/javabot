package javabot.config

import com.mongodb.ServerAddress
import javabot.JavabotConfig
import org.aeonbits.owner.ConfigFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DomainProducersTest {
    @Test
    fun mongoClientUsesConfiguredHostAndPort() {
        val settings = mapOf("database.host" to "mongo.invalid", "database.port" to "27018")
        val config = ConfigFactory.create(JavabotConfig::class.java, settings)

        DomainProducers().mongoClient(config).use {
            assertEquals(
                listOf(ServerAddress("mongo.invalid", 27018)),
                it.clusterDescription.clusterSettings.hosts,
            )
        }
    }
}
