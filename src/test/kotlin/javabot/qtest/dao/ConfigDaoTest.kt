package javabot.qtest.dao

import com.mongodb.client.model.Updates
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.util.concurrent.TimeUnit.DAYS
import javabot.commands.Configure
import javabot.dao.BaseServiceTest
import javabot.dao.ConfigDao
import javabot.model.Config
import javabot.model.Logs
import org.bson.Document
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@QuarkusTest
class ConfigDaoTest : BaseServiceTest() {
    @Inject private lateinit var configDao: ConfigDao
    @Inject private lateinit var configure: Configure

    @Test
    fun changingHistoryLengthUpdatesLogExpiry() {
        val original = configDao.get().historyLength
        try {
            for (months in listOf(original + 1, 801)) {
                setHistoryLength(months)
                assertEquals(DAYS.toSeconds(months * 31L), logExpiry())
            }

            for (months in listOf(-1, 802)) {
                val response =
                    configure.handleMessage(
                        message("~admin configure --property=historyLength --value=$months")
                    )
                assertEquals(
                    "History length must be between 1 and 801 months, or 0 to keep logs forever.",
                    response[0].value,
                )
                assertEquals(801, configDao.get().historyLength)
                assertEquals(DAYS.toSeconds(801 * 31L), logExpiry())
            }

            setHistoryLength(0)
            assertNull(logExpiry())
        } finally {
            setHistoryLength(original)
        }
    }

    @Test
    fun newConfigKeepsLogsForever() {
        val original = configDao.get()
        try {
            setHistoryLength(12)
            configDao.delete(original.id)

            assertEquals(0, configDao.get().historyLength)
            assertNull(logExpiry())
        } finally {
            configDao.delete(configDao.get().id)
            configDao.save(original)
        }
    }

    @Test
    fun configWithRemovedFieldStillLoads() {
        val saved = configDao.get()
        val collection =
            datastore.database.getCollection(
                datastore.getCollection(Config::class.java).namespace.collectionName
            )
        val query = Document("_id", saved.id)
        collection.updateOne(query, Updates.set("minimumNickServAge", 14))

        val loaded = configDao.get()
        assertEquals(saved.id, loaded.id)
        assertEquals(saved.operations, loaded.operations)

        configDao.save(loaded)
        assertNull(collection.find(query).first()!!["minimumNickServAge"])
    }

    private fun setHistoryLength(months: Int) {
        val config = configDao.get()
        config.historyLength = months
        configDao.save(config)
    }

    private fun logExpiry(): Long? =
        datastore
            .getCollection(Logs::class.java)
            .listIndexes()
            .first { it["key"] == Document("updated", 1) }
            .let { (it["expireAfterSeconds"] as Number?)?.toLong() }
}
