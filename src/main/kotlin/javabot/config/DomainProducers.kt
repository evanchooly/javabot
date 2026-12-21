package javabot.config

import com.antwerkz.sofia.Sofia
import com.mongodb.MongoClientSettings
import com.mongodb.MongoException
import com.mongodb.ServerAddress
import com.mongodb.client.MongoClient
import com.mongodb.client.MongoClients
import dev.morphia.Datastore
import dev.morphia.DatastoreImpl
import dev.morphia.Morphia
import dev.morphia.config.ManualMorphiaConfig
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Produces
import javabot.JavabotConfig
import javabot.model.Factoid
import javabot.model.javadoc.JavadocClass
import net.thauvin.erik.bitly.Bitly
import org.aeonbits.owner.Config.Key
import org.aeonbits.owner.ConfigFactory
import org.slf4j.LoggerFactory

@ApplicationScoped
class DomainProducers {
    companion object {
        private val LOG = LoggerFactory.getLogger(DomainProducers::class.java)
    }

    @Produces
    @ApplicationScoped
    fun mongoClient(config: JavabotConfig): MongoClient =
        MongoClients.create(
            MongoClientSettings.builder()
                .applyToClusterSettings {
                    it.hosts(listOf(ServerAddress(config.databaseHost(), config.databasePort())))
                }
                .build()
        )

    @Produces
    @ApplicationScoped
    fun javabotConfig(): JavabotConfig {
        val config =
            ConfigFactory.create(
                JavabotConfig::class.java,
                HashMap<Any, Any>(),
                System.getProperties(),
                System.getenv(),
            )
        return validateJavabotConfig(config)
    }

    @Produces
    @ApplicationScoped
    fun datastore(mongoClient: MongoClient, config: JavabotConfig): Datastore {
        val datastore =
            Morphia.createDatastore(
                mongoClient,
                ManualMorphiaConfig()
                    .database(config.databaseName())
                    .enablePolymorphicQueries(true)
                    .autoImportModels(true)
                    .packages(
                        listOf(
                            JavadocClass::class.java.packageName,
                            Factoid::class.java.packageName,
                        )
                    ),
            )
        createIndexes(datastore as DatastoreImpl)
        return datastore
    }

    // one collection at a time, so that old duplicates in one don't stop the bot or the other
    // indexes
    private fun createIndexes(datastore: DatastoreImpl) {
        for (entity in datastore.mapper.mappedEntities) {
            try {
                datastore.ensureIndexes(entity.type)
            } catch (e: MongoException) {
                LOG.error("Could not create the indexes for ${entity.type.simpleName}", e)
            }
        }
    }

    // @Dependent (the CDI default pseudo-scope, so no scope annotation here), not
    // @ApplicationScoped: a normal-scoped (e.g. @ApplicationScoped) producer method is
    // forbidden by the CDI spec from returning null (IllegalProductException) -- caught
    // empirically by ShortenerTest once UrlCacheService's `@Inject bitly: Bitly?` field started
    // resolving through this producer for the first time (Task 15/18's combined report). Bitly
    // is a cheap stateless wrapper, so a new instance per injection point is harmless.
    @Produces
    fun bitly(config: JavabotConfig): Bitly? {
        val bitlyToken = config.bitlyToken()
        return if (bitlyToken != "") Bitly(bitlyToken) else null
    }
}

/**
 * Shared by [DomainProducers.javabotConfig] and the `%test` config producer so both the production
 * and `%test` config producers enforce the same "no missing @Key-annotated properties" invariant.
 */
fun validateJavabotConfig(config: JavabotConfig): JavabotConfig {
    @Suppress("UNCHECKED_CAST")
    val configClass = config.javaClass.interfaces[0] as Class<JavabotConfig>
    val missingKeys = ArrayList<String>()
    for (method in configClass.declaredMethods) {
        try {
            val annotation = method.getDeclaredAnnotation(Key::class.java)
            if (
                annotation != null &&
                    method.parameterCount == 0 &&
                    method.returnType != Void::class.java &&
                    method.invoke(config) == null
            ) {
                missingKeys.add(annotation.value)
            }
        } catch (e: ReflectiveOperationException) {
            throw RuntimeException(e.message, e)
        }
    }
    if (missingKeys.isNotEmpty()) {
        throw RuntimeException(Sofia.configurationMissingProperties(missingKeys))
    }
    return config
}
