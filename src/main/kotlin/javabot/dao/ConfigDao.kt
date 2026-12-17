package javabot.dao

import com.antwerkz.sofia.Sofia
import com.mongodb.MongoCommandException
import com.mongodb.client.model.IndexOptions
import dev.morphia.Datastore
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeUnit.SECONDS
import javabot.JavabotConfig
import javabot.database.UpgradeScript
import javabot.model.Config
import javabot.model.Logs
import javabot.model.Persistent
import javabot.operations.BotOperation
import org.bson.Document

@Singleton
class ConfigDao
@Inject
constructor(
    ds: Datastore,
    var javabotConfig: JavabotConfig,
    private val operations: Instance<BotOperation>,
    private val upgradeScripts: Instance<UpgradeScript>,
) : BaseDao<Config>(ds, Config::class.java) {
    fun listOperations(): List<BotOperation> = operations.toList()

    fun listUpgradeScripts(): List<UpgradeScript> = upgradeScripts.toList()

    fun get(): Config {
        var config: Config? = ds.find(Config::class.java).first()
        if (config == null) {
            config = create()
        }
        return config
    }

    private fun create(): Config {
        val config = Config()
        config.url = javabotConfig.url()
        config.nick = javabotConfig.nick()
        config.password = javabotConfig.password() // optional
        config.server = javabotConfig.ircHost()
        config.port = javabotConfig.ircPort()
        config.trigger = "~"
        for (operation in listOperations()) {
            config.operations.add(operation.getName())
        }
        updateHistoryIndex(config.historyLength)
        save(config)
        return config
    }

    override fun save(entity: Persistent) {
        if (entity is Config) {
            val old = find(entity.id)
            if (old != null && old.historyLength != entity.historyLength) {
                // MongoDB can't store an expiry over 801 months
                require(entity.historyLength in 0..801) { Sofia.historyLength() }
                updateHistoryIndex(entity.historyLength)
            }
        }
        super.save(entity)
    }

    private fun updateHistoryIndex(historyLength: Int) {
        val collection = ds.getCollection(Logs::class.java)
        try {
            collection.dropIndex("updated_1")
        } catch (e: MongoCommandException) {
            // no such collection (26) or index (27) yet
            if (e.errorCode !in 26..27) throw e
        }

        val options = IndexOptions()
        // without an expiry the logs stay forever, but the log pages still need the index
        if (historyLength > 0) {
            options.expireAfter(TimeUnit.DAYS.toSeconds(historyLength * 31L), SECONDS)
        }
        options.background(java.lang.Boolean.TRUE)
        collection.createIndex(Document("updated", 1), options)
    }
}
