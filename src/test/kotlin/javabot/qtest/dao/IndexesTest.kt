package javabot.qtest.dao

import com.mongodb.client.MongoClient
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import javabot.BaseTest
import javabot.JavabotConfig
import javabot.config.DomainProducers
import javabot.model.Admin
import org.aeonbits.owner.ConfigFactory
import org.bson.Document
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class IndexesTest : BaseTest() {
    @Inject private lateinit var mongoClient: MongoClient

    @Test
    fun declaredIndexesAreCreated() {
        val indexes = datastore.getCollection(Admin::class.java).listIndexes().toList()
        assertTrue(
            indexes.any {
                it["key"] == Document("emailAddress", 1) && it.getBoolean("unique", false)
            },
            indexes.toString(),
        )
    }

    @Test
    fun duplicatesInOneCollectionDoNotStopTheOthers() {
        val name = "javabot-index-test"
        val database = mongoClient.getDatabase(name)
        try {
            val admin = { Document("emailAddress", "same@example.com") }
            database.getCollection("admins").insertMany(listOf(admin(), admin()))
            val config =
                ConfigFactory.create(JavabotConfig::class.java, mapOf("database.name" to name))

            DomainProducers().datastore(mongoClient, config)

            for (collection in listOf("throttled", "channels", "factoids", "shuns")) {
                assertTrue(
                    database.getCollection(collection).listIndexes().toList().size > 1,
                    collection,
                )
            }
        } finally {
            database.drop()
        }
    }
}
